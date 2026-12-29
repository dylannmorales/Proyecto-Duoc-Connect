import { beforeEach, describe, expect, it, vi } from 'vitest';
import { crearToken, iniciarSesion } from '@/test/app';
import { estudiante } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';
import { registerSessionExpiredHandler } from './auth-session';
import { apiClient } from './axios';

const nuevoToken = crearToken(3600) + 'nuevo';

function renovarCon(token = nuevoToken) {
  api.on('POST /auth/refresh', () => ({ accessToken: token, refreshToken: 'refresh-2', user: estudiante }));
}

describe('cliente HTTP y renovación de sesión', () => {
  const alExpirar = vi.fn();

  beforeEach(() => {
    alExpirar.mockReset();
    registerSessionExpiredHandler(alExpirar);
    return () => registerSessionExpiredHandler(null);
  });

  it('envía el token vigente sin renovarlo', async () => {
    const token = crearToken(3600);
    iniciarSesion(estudiante, token);
    api.on('GET /grupos', () => []);

    await apiClient.get('/grupos');

    expect(api.ultima('GET /grupos').authorization).toBe(`Bearer ${token}`);
    expect(api.llamadas('POST /auth/refresh')).toHaveLength(0);
  });

  it('sin sesión no envía cabecera de autorización', async () => {
    api.on('GET /status', () => ({}));
    await apiClient.get('/status');
    expect(api.ultima('GET /status').authorization).toBeNull();
  });

  it('renueva una sola vez aunque salgan varias peticiones con el token por vencer', async () => {
    iniciarSesion(estudiante, crearToken(10));
    renovarCon();
    api.on('GET /grupos', () => []);
    api.on('GET /apuntes', () => []);

    await Promise.all([apiClient.get('/grupos'), apiClient.get('/apuntes')]);

    expect(api.llamadas('POST /auth/refresh')).toHaveLength(1);
    expect(api.ultima('POST /auth/refresh').body).toEqual({ refreshToken: 'refresh-1' });
    expect(api.ultima('GET /grupos').authorization).toBe(`Bearer ${nuevoToken}`);
    expect(api.ultima('GET /apuntes').authorization).toBe(`Bearer ${nuevoToken}`);
    expect(localStorage.getItem('refreshToken')).toBe('refresh-2');
  });

  it('ante un 401 renueva el token y repite la petición original', async () => {
    iniciarSesion(estudiante);
    renovarCon();
    api.on('GET /grupos', ({ authorization }) =>
      authorization === `Bearer ${nuevoToken}` ? ['ok'] : apiError(401, 'Token inválido'),
    );

    const { data } = await apiClient.get('/grupos');

    expect(data.data).toEqual(['ok']);
    expect(api.llamadas('GET /grupos')).toHaveLength(2);
  });

  it('si tras renovar sigue sin permiso, entrega el error y no entra en un ciclo', async () => {
    iniciarSesion(estudiante);
    renovarCon();
    api.on('GET /admin/stats', () => apiError(403, 'Sin permisos'));

    await expect(apiClient.get('/admin/stats')).rejects.toMatchObject({ response: { status: 403 } });

    expect(api.llamadas('GET /admin/stats')).toHaveLength(2);
    expect(alExpirar).not.toHaveBeenCalled();
  });

  it('si no se puede renovar, borra la sesión y avisa', async () => {
    iniciarSesion(estudiante);
    api.on('GET /grupos', () => apiError(401, 'Token inválido'));
    api.on('POST /auth/refresh', () => apiError(401, 'Refresh vencido'));

    await expect(apiClient.get('/grupos')).rejects.toBeTruthy();

    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.getItem('refreshToken')).toBeNull();
    expect(localStorage.getItem('user')).toBeNull();
    expect(alExpirar).toHaveBeenCalled();
  });

  it('un error que no es de sesión no intenta renovar', async () => {
    iniciarSesion(estudiante);
    api.on('GET /grupos', () => apiError(500, 'Error interno'));
    await expect(apiClient.get('/grupos')).rejects.toMatchObject({ response: { status: 500 } });
    expect(api.llamadas('POST /auth/refresh')).toHaveLength(0);
  });
});
