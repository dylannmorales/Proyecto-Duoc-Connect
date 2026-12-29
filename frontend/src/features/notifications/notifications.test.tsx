import { screen, waitFor } from '@testing-library/react';
import { expect, it } from 'vitest';
import { abrir, rutaActual } from '@/test/app';
import { pagina } from '@/test/datos';
import { api } from '@/test/fakeApi';

const aviso = (id: string, extra = {}) => ({
  id,
  tipo: 'INVITACION',
  titulo: `Aviso ${id}`,
  mensaje: 'Te invitaron a un grupo',
  enlace: '/invitaciones',
  leida: false,
  createdAt: '2026-05-04T15:30:00Z',
  ...extra,
});

it('la campana cuenta las no leídas y se pueden marcar una a una o todas', async () => {
  let noLeidas = 12;
  api.on('GET /notificaciones/no-leidas', () => ({ count: noLeidas }));
  api.on('GET /notificaciones', () => pagina([aviso('1'), aviso('2', { leida: true, enlace: null })]));
  api.on('PATCH /notificaciones/:id/leida', () => {
    noLeidas = 3;
    return null;
  });
  api.on('PATCH /notificaciones/leer-todas', () => {
    noLeidas = 0;
    return null;
  });
  const user = abrir('/');
  expect(await screen.findByText('9+')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Notificaciones' }));
  await user.click(await screen.findByRole('button', { name: 'Marcar leída' }));
  expect(await screen.findByText('3')).toBeInTheDocument();
  expect(api.ultima('PATCH /notificaciones/:id/leida').url).toBe('/notificaciones/1/leida');
  await user.click(screen.getByRole('button', { name: 'Marcar todas leídas' }));
  await waitFor(() => expect(screen.queryByRole('button', { name: 'Marcar todas leídas' })).not.toBeInTheDocument());
});

it('abrir una notificación la marca como leída y lleva a su enlace', async () => {
  api.on('GET /notificaciones/no-leidas', () => ({ count: 1 }));
  api.on('GET /notificaciones', () => pagina([aviso('1')]));
  api.on('PATCH /notificaciones/:id/leida', () => null);
  api.on('GET /invitaciones', () => []);
  const user = abrir('/');
  await user.click(await screen.findByRole('button', { name: 'Notificaciones' }));
  await user.click(await screen.findByRole('link', { name: 'Ver' }));
  expect(rutaActual()).toBe('/invitaciones');
  await waitFor(() => expect(api.llamadas('PATCH /notificaciones/:id/leida')).toHaveLength(1));
});

it('sin notificaciones lo indica y no muestra contador', async () => {
  api.on('GET /notificaciones', () => pagina([]));
  const user = abrir('/');
  await user.click(await screen.findByRole('button', { name: 'Notificaciones' }));
  expect(await screen.findByText('Sin notificaciones')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Cerrar' }));
  expect(screen.queryByText('Sin notificaciones')).not.toBeInTheDocument();
});
