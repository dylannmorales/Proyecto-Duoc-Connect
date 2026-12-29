import { render, screen, waitFor } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { expect } from 'vitest';
import { AppProviders } from '@/app/providers';
import type { Usuario } from '@/shared/types/api.types';
import { api } from './fakeApi';
import { estudiante } from './datos';

/** JWT sin firma válida: el frontend solo lee la expiración y el tipo. */
export function crearToken(segundos: number, tipo = 'access') {
  const payload = { exp: Math.floor(Date.now() / 1000) + segundos, type: tipo };
  return `h.${btoa(JSON.stringify(payload))}.f`;
}

export function iniciarSesion(usuario: Usuario, token = crearToken(3600)) {
  localStorage.setItem('accessToken', token);
  localStorage.setItem('refreshToken', 'refresh-1');
  localStorage.setItem('user', JSON.stringify(usuario));
  api.on('GET /usuarios/me', () => usuario);
}

/** Abre la aplicación completa (rutas, sesión y menú reales) en una dirección. */
export function abrir(ruta: string, { usuario = estudiante }: { usuario?: Usuario | null } = {}) {
  if (usuario) iniciarSesion(usuario);
  window.history.pushState(null, '', ruta);
  render(<AppProviders />);
  return userEvent.setup();
}

/** Elige una opción en uno de los selectores propios (Combobox). */
export async function elegir(user: UserEvent, campo: RegExp, opcion: string) {
  await user.click(await screen.findByRole('combobox', { name: campo }));
  await user.click(await screen.findByRole('option', { name: opcion }));
}

export const rutaActual = () => window.location.pathname + window.location.search;

/**
 * Selector "Asignatura" de una ventana. Se busca dentro de ella y no por etiqueta porque la página
 * de atrás tiene un filtro con el mismo id.
 */
export async function elegirAsignatura(user: UserEvent, ventana: HTMLElement, opcion: string) {
  const selector = ventana.querySelector<HTMLButtonElement>('#asignaturaId')!;
  await waitFor(() => expect(selector).toBeEnabled());
  await user.click(selector);
  await user.click(await screen.findByRole('option', { name: opcion }));
}
