import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, beforeEach, expect, vi } from 'vitest';
import { api } from './fakeApi';
import { CARRERAS, ASIGNATURAS, HABILIDADES, SEDES } from './datos';
import { queryClient } from '@/shared/lib/queryClient';

vi.mock('@stomp/stompjs', async () => ({ Client: (await import('./fakeStomp')).FakeClient }));
vi.mock('sockjs-client', () => ({ default: class {} }));

// jsdom no implementa estas funciones del navegador.
Element.prototype.scrollTo = () => {};
window.scrollTo = () => {};
URL.createObjectURL = () => 'blob:prueba';
URL.revokeObjectURL = () => {};

queryClient.setDefaultOptions({ queries: { staleTime: 1000 * 60 * 5, retry: false } });

beforeEach(() => {
  localStorage.clear();
  queryClient.clear();
  api.reset();
  api.on('GET /catalogos/carreras', () => CARRERAS);
  api.on('GET /catalogos/sedes', () => SEDES);
  api.on('GET /catalogos/habilidades', () => HABILIDADES);
  api.on('GET /catalogos/asignaturas', ({ query }) => ASIGNATURAS[String(query.carreraId)] ?? []);
  api.on('GET /auth/form-token', () => ({ token: 'token-formulario', expiresInSeconds: 600 }));
  api.on('GET /notificaciones/no-leidas', () => ({ count: 0 }));
});

afterEach(() => {
  cleanup();
  expect(api.sinManejar(), 'La pantalla llamó a rutas que la prueba no simuló').toEqual([]);
});
