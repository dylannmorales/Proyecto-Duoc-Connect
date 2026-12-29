import { screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { abrir } from '@/test/app';
import { administrador, adminUsuario, pagina } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';

const FECHA = '2026-05-04T15:30:00Z';
const autor = { usuarioId: 'u2', usuarioNombre: 'Benjamín Díaz', usuarioEmail: 'benjamin@duocuc.cl' };
const carreraNombre = 'Ingeniería en Informática';

beforeEach(() => {
  api.on('GET /admin/stats', () => ({
    totalUsuarios: 31,
    usuariosActivos: 30,
    totalGrupos: 12,
    totalApuntes: 45,
    totalPreguntas: 22,
    totalRespuestas: 67,
    totalMensajes: 210,
    buscandoCompanero: 9,
  }));
  api.on('GET /status', () => ({ application: 'x', version: '1', status: 'UP' }));
});

async function abrirSeccion(nombre: string) {
  const user = abrir('/admin', { usuario: administrador });
  await user.click(await screen.findByRole('button', { name: nombre }));
  return user;
}

it('el resumen muestra los totales', async () => {
  abrir('/admin', { usuario: administrador });
  expect(await screen.findByText('31')).toBeInTheDocument();
  expect(screen.getByText('210')).toBeInTheDocument();
});

/** El selector de rol no tiene etiqueta; se reconoce por el valor que muestra. */
const selectorDeRol = (fila: HTMLElement) =>
  within(fila).getAllByRole('combobox').find((c) => /^(Estudiante|Administrador)$/.test(c.textContent ?? ''))!;

describe('usuarios', () => {
  it('cambia el rol y desactiva a otros, pero nunca a sí mismo', async () => {
    api.on('GET /admin/usuarios', () =>
      pagina([adminUsuario(), adminUsuario({ id: 'admin', nombre: 'Marta Rojas', rol: 'ADMINISTRADOR' })]),
    );
    api.on('PATCH /admin/usuarios/:id/rol', () => adminUsuario({ rol: 'ADMINISTRADOR' }));
    api.on('PATCH /admin/usuarios/:id/estado', () => adminUsuario({ activo: false }));
    const user = await abrirSeccion('Usuarios');
    const fila = (await screen.findByText('Benjamín Díaz')).closest('tr')!;
    const propia = within(screen.getByRole('table')).getByText('Marta Rojas').closest('tr')!;
    expect(within(propia).getByRole('button', { name: 'Activo' })).toBeDisabled();
    expect(selectorDeRol(propia)).toBeDisabled();

    await user.click(selectorDeRol(fila));
    await user.click(await screen.findByRole('option', { name: 'Administrador' }));
    await waitFor(() =>
      expect(api.ultima('PATCH /admin/usuarios/:id/rol')).toMatchObject({ url: '/admin/usuarios/u2/rol', body: { rol: 'ADMINISTRADOR' } }),
    );
    await user.click(await within(fila).findByRole('button', { name: 'Activo' }));
    await waitFor(() => expect(api.ultima('PATCH /admin/usuarios/:id/estado').body).toEqual({ activo: false }));
  });

  it('muestra el motivo si el backend no permite el cambio', async () => {
    api.on('GET /admin/usuarios', () => pagina([adminUsuario({ activo: false })]));
    api.on('PATCH /admin/usuarios/:id/estado', () => apiError(409, 'No se puede modificar este usuario'));
    const user = await abrirSeccion('Usuarios');
    await user.click(await screen.findByRole('button', { name: 'Inactivo' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No se puede modificar este usuario');
  });

  it('cambiar de sección vuelve a la primera página', async () => {
    api.on('GET /admin/usuarios', ({ query }) => pagina([adminUsuario()], { page: Number(query.page), totalPages: 2, last: query.page === 1 }));
    api.on('GET /admin/apuntes', () => pagina([]));
    const user = await abrirSeccion('Usuarios');
    await user.click(await screen.findByRole('button', { name: 'Siguiente' }));
    expect(await screen.findByText('Página 2 de 2')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Apuntes' }));
    expect(await screen.findByText('No hay apuntes registrados.')).toBeInTheDocument();
    expect(api.ultima('GET /admin/apuntes').query).toMatchObject({ page: 0 });
  });
});

/** Las secciones de moderación comparten el flujo ver, editar y eliminar. */
const secciones = [
  {
    seccion: 'Apuntes',
    ruta: '/admin/apuntes',
    item: { id: 'x1', titulo: 'Normalización', descripcion: 'Resumen', ...autor, carreraNombre, asignaturaNombre: 'BDD', nombreArchivo: 'n.pdf', createdAt: FECHA },
    detalle: ['Detalle del apunte', 'n.pdf'],
    campo: 'Título',
    enviado: { titulo: 'Corregido', descripcion: 'Resumen' },
  },
  {
    seccion: 'Preguntas',
    ruta: '/admin/foro/preguntas',
    item: { id: 'x1', titulo: '¿Qué es JPA?', contenido: 'No entiendo', ...autor, asignaturaNombre: 'BDD', votos: 3, totalRespuestas: 1, createdAt: FECHA },
    detalle: ['Detalle de la pregunta', 'No entiendo'],
    campo: 'Título',
    enviado: { titulo: 'Corregido', contenido: 'No entiendo' },
  },
  {
    seccion: 'Respuestas',
    ruta: '/admin/foro/respuestas',
    item: { id: 'x1', preguntaId: 'p1', preguntaTitulo: '¿Qué es JPA?', ...autor, contenido: 'Es un estándar', votos: 1, aceptada: false, createdAt: FECHA },
    detalle: ['Detalle de la respuesta', '¿Qué es JPA?'],
    campo: 'Contenido',
    enviado: { contenido: 'Corregido' },
  },
  {
    seccion: 'Grupos',
    ruta: '/admin/grupos',
    item: { id: 'x1', nombre: 'Capstone', descripcion: null, creadorId: 'u2', creadorNombre: 'Benjamín Díaz', creadorEmail: 'benjamin@duocuc.cl', carreraNombre, asignaturaNombre: null, privado: true, maxMiembros: 5, totalMiembros: 3, codigoInvitacion: 'ZZZ999', createdAt: FECHA },
    detalle: ['Detalle del grupo', 'ZZZ999'],
    campo: 'Nombre',
    enviado: { nombre: 'Corregido', descripcion: '' },
  },
  {
    seccion: 'Mensajes',
    ruta: '/admin/mensajes',
    item: { id: 'x1', grupoId: 'g1', grupoNombre: 'Capstone', ...autor, contenido: 'Hola', createdAt: FECHA },
    detalle: ['Detalle del mensaje', 'Capstone'],
    campo: 'Contenido',
    enviado: { contenido: 'Corregido' },
  },
  {
    seccion: 'Perfiles',
    ruta: '/admin/perfiles-proyecto',
    item: { ...autor, usuarioId: 'x1', carreraNombre, bio: 'Hola', buscandoCompanero: true, visibilidad: 'SOLO_CARRERA', updatedAt: FECHA },
    detalle: ['Perfil de compañero', 'Hola'],
    campo: 'Bio',
    enviado: { bio: 'Corregido', buscandoCompanero: true },
  },
];

describe.each(secciones)('moderar $seccion', ({ seccion, ruta, item, detalle, campo, enviado }) => {
  beforeEach(() => api.on(`GET ${ruta}`, () => pagina([item])));

  it('muestra el detalle', async () => {
    const user = await abrirSeccion(seccion);
    await user.click(await screen.findByRole('button', { name: 'Ver' }));
    const modal = screen.getByRole('heading', { name: detalle[0] }).closest<HTMLElement>('.modal-panel')!;
    expect(within(modal).getByText(detalle[1])).toBeInTheDocument();
    await user.click(within(modal).getByRole('button', { name: '✕' }));
    expect(screen.queryByRole('heading', { name: detalle[0] })).not.toBeInTheDocument();
  });

  it('guarda la edición', async () => {
    api.on(`PATCH ${ruta}/:id`, () => item);
    const user = await abrirSeccion(seccion);
    await user.click(await screen.findByRole('button', { name: 'Editar' }));
    const entrada = screen.getByLabelText(new RegExp(`^${campo}`));
    await user.clear(entrada);
    await user.type(entrada, 'Corregido');
    await user.click(screen.getByRole('button', { name: 'Guardar' }));
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Guardar' })).not.toBeInTheDocument());
    expect(api.ultima(`PATCH ${ruta}/:id`)).toMatchObject({ url: `${ruta}/x1`, body: enviado });
  });

  it('elimina solo si se confirma, y avisa si falla', async () => {
    api.on(`DELETE ${ruta}/:id`, () => apiError(500, 'No se pudo eliminar'));
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const user = await abrirSeccion(seccion);
    await user.click(await screen.findByRole('button', { name: 'Eliminar' }));
    expect(confirmar).toHaveBeenCalledOnce();
    expect(api.llamadas(`DELETE ${ruta}/:id`)).toHaveLength(0);

    confirmar.mockReturnValue(true);
    await user.click(screen.getByRole('button', { name: 'Eliminar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo eliminar');

    api.on(`DELETE ${ruta}/:id`, () => null);
    api.on(`GET ${ruta}`, () => pagina([]));
    await user.click(screen.getByRole('button', { name: 'Eliminar' }));
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Eliminar' })).not.toBeInTheDocument());
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});

it('descarga el PDF de un apunte para revisarlo', async () => {
  api.on('GET /admin/apuntes', () => pagina([secciones[0].item]));
  api.on('GET /admin/apuntes/:id/descargar', () => new Blob(['%PDF']));
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  const user = await abrirSeccion('Apuntes');
  await user.click(await screen.findByRole('button', { name: 'Descargar PDF' }));
  await waitFor(() => expect(click).toHaveBeenCalledOnce());
  api.on('GET /admin/apuntes/:id/descargar', () => apiError(404, 'El archivo no existe'));
  await user.click(screen.getByRole('button', { name: 'Descargar PDF' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('El archivo no existe');
});

it('modera fotos de perfil', async () => {
  let fotos = [{ ...autor, carreraNombre, fotoUrl: '/uploads/b.png', updatedAt: FECHA }];
  api.on('GET /admin/fotos-perfil', () => pagina(fotos));
  api.on('DELETE /admin/fotos-perfil/:id', () => {
    fotos = [];
    return null;
  });
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  const user = await abrirSeccion('Fotos');
  await user.click(await screen.findByRole('button', { name: 'Ver' }));
  expect(screen.getByRole('heading', { name: 'Foto de perfil' })).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: '✕' }));
  await user.click(screen.getByRole('button', { name: 'Eliminar' }));
  expect(await screen.findByText('No hay fotos de perfil subidas.')).toBeInTheDocument();
  expect(api.ultima('DELETE /admin/fotos-perfil/:id').url).toBe('/admin/fotos-perfil/u2');
});
