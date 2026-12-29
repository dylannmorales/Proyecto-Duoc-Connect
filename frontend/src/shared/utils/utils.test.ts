import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios';
import { renderHook, act } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { matchScoreColor } from '@/features/companions/utils/constants';
import { puedeEditarGrupo } from '@/features/groups/utils/permisos';
import { buildGmailShareUrl } from '@/features/groups/utils/shareGroup';
import { useDebounce } from '@/shared/hooks/useDebounce';
import { decodeJwtPayload, isAccessTokenExpiringSoon } from '@/shared/lib/auth-session';
import { crearToken } from '@/test/app';
import { grupo } from '@/test/datos';
import { sonCorreosValidos } from './email';
import { getApiErrorMessage } from './errors';

function errorDeApi(error: unknown) {
  const config = { headers: new AxiosHeaders() } as InternalAxiosRequestConfig;
  return new AxiosError('Request failed', 'ERR', config, null, {
    status: 400,
    statusText: '',
    headers: {},
    config,
    data: { error },
  });
}

describe('getApiErrorMessage', () => {
  it('muestra todos los errores de validación juntos', () => {
    const error = errorDeApi({
      message: 'Datos inválidos',
      details: [
        { field: 'nombre', message: 'El nombre es obligatorio' },
        { field: 'semestre', message: 'El semestre máximo es 8' },
      ],
    });
    expect(getApiErrorMessage(error)).toBe('El nombre es obligatorio. El semestre máximo es 8');
  });

  it('usa el mensaje del backend si no hay detalles', () => {
    expect(getApiErrorMessage(errorDeApi({ message: 'Grupo lleno', details: [] }))).toBe('Grupo lleno');
  });

  it('usa el texto de respaldo cuando no es un error conocido', () => {
    expect(getApiErrorMessage('algo raro', 'No se pudo guardar')).toBe('No se pudo guardar');
  });
});

describe('correos institucionales', () => {
  it.each([
    [['ana@duocuc.cl', 'BENJA@DUOCUC.CL'], true],
    [['ana@gmail.com'], false],
    [['ana@duocuc.cl', 'ana@duocuc.cl.falso.com'], false],
    [['a b@duocuc.cl'], false],
  ])('%j es válido: %s', (correos, esperado) => {
    expect(sonCorreosValidos(correos)).toBe(esperado);
  });
});

describe('sesión', () => {
  it('considera vencido un token al que le quedan menos de 90 segundos', () => {
    expect(isAccessTokenExpiringSoon(crearToken(3600))).toBe(false);
    expect(isAccessTokenExpiringSoon(crearToken(60))).toBe(true);
  });

  it('no acepta un refresh token ni un texto cualquiera como token de acceso', () => {
    expect(isAccessTokenExpiringSoon(crearToken(3600, 'refresh'))).toBe(true);
    expect(isAccessTokenExpiringSoon('no-es-un-jwt')).toBe(true);
    expect(decodeJwtPayload('a.%%%.c')).toBeNull();
  });
});

describe('puedeEditarGrupo', () => {
  it('permite al administrador del grupo y al creador que sigue dentro', () => {
    expect(puedeEditarGrupo(grupo({ creadorId: 'otro', rolEnGrupo: 'ADMIN_GRUPO' }), 'u1')).toBe(true);
    expect(puedeEditarGrupo(grupo({ creadorId: 'u1', rolEnGrupo: 'MIEMBRO' }), 'u1')).toBe(true);
  });

  it('no permite a un integrante común, a quien salió ni a un visitante', () => {
    expect(puedeEditarGrupo(grupo({ creadorId: 'otro', rolEnGrupo: 'MIEMBRO' }), 'u1')).toBe(false);
    expect(puedeEditarGrupo(grupo({ esMiembro: false }), 'u1')).toBe(false);
    expect(puedeEditarGrupo(grupo(), undefined)).toBe(false);
  });
});

it('buildGmailShareUrl conserva tildes, saltos de línea y el vínculo', () => {
  const url = new URL(buildGmailShareUrl('Invitación', '¡Hola!\nhttps://x.cl/a?b=1&c=2'));
  expect(url.searchParams.get('su')).toBe('Invitación');
  expect(url.searchParams.get('body')).toBe('¡Hola!\nhttps://x.cl/a?b=1&c=2');
});

it.each([
  [75, 'green'],
  [74, 'yellow'],
  [50, 'yellow'],
  [49, 'gray'],
])('matchScoreColor(%i) es %s', (puntaje, color) => {
  expect(matchScoreColor(puntaje)).toContain(color);
});

it('useDebounce entrega solo el último valor tras la pausa', () => {
  vi.useFakeTimers();
  try {
    const { result, rerender } = renderHook(({ v }) => useDebounce(v, 300), { initialProps: { v: '' } });
    rerender({ v: 'ba' });
    act(() => void vi.advanceTimersByTime(200));
    rerender({ v: 'bases' });
    act(() => void vi.advanceTimersByTime(200));
    expect(result.current).toBe('');
    act(() => void vi.advanceTimersByTime(100));
    expect(result.current).toBe('bases');
  } finally {
    vi.useRealTimers();
  }
});
