import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { abrir, elegir, rutaActual } from '@/test/app';
import { companero, grupo, invitacion, mensaje, miembro, pagina, perfil } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';

describe('buscar compañeros', () => {
  it('muestra las recomendaciones y permite buscar por habilidad y volver', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    api.on('GET /companeros/recomendaciones', () => [companero()]);
    api.on('GET /companeros/buscar', () => [companero({ usuarioId: 'u3', nombre: 'Carla Pérez', matchScore: 40, asignaturasEnComun: 0 })]);
    const user = abrir('/companeros');
    const enlace = await screen.findByRole('link', { name: 'Benjamín Díaz' });
    expect(enlace).toHaveAttribute('href', '/companeros/u2');
    expect(screen.getByText('82%')).toBeInTheDocument();
    expect(screen.getByText('2 asignaturas en común')).toBeInTheDocument();
    expect(screen.getByText('React · Intermedio')).toBeInTheDocument();

    await elegir(user, /^Habilidad/, 'React');
    await user.click(screen.getByRole('button', { name: 'Buscar compañeros' }));
    expect(await screen.findByRole('link', { name: 'Carla Pérez' })).toBeInTheDocument();
    expect(api.ultima('GET /companeros/buscar').query).toMatchObject({ habilidadId: 'h2', limit: 20 });
    expect(screen.getByRole('heading', { name: 'Resultados de búsqueda' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Ver recomendaciones' }));
    expect(screen.getByRole('link', { name: 'Benjamín Díaz' })).toBeInTheDocument();
  });

  it('avisa a quien no activó la búsqueda que no aparece', async () => {
    api.on('GET /companeros/perfil', () => perfil({ buscandoCompanero: false }));
    api.on('GET /companeros/recomendaciones', () => []);
    abrir('/companeros');
    expect(await screen.findByText('Aún no apareces en las búsquedas')).toBeInTheDocument();
    expect(await screen.findByText(/No hay compañeros disponibles/)).toBeInTheDocument();
  });

  it('muestra el error si la búsqueda falla', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    api.on('GET /companeros/recomendaciones', () => []);
    api.on('GET /companeros/buscar', () => apiError(500, 'Error interno'));
    const user = abrir('/companeros');
    await user.click(await screen.findByRole('button', { name: 'Buscar compañeros' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Error interno');
  });
});

describe('perfil de un compañero', () => {
  const ajeno = perfil({
    usuarioId: 'u2',
    nombre: 'Benjamín Díaz',
    matchScore: 82,
    asignaturasEnComun: 1,
    disponibilidades: [
      { diaSemana: 2, horaInicio: '18:00:00', horaFin: '20:00:00' },
      { diaSemana: 0, horaInicio: '14:00:00', horaFin: '16:00:00' },
      { diaSemana: 0, horaInicio: '08:00:00', horaFin: '10:00:00' },
    ],
  });
  const libre = { grupoId: 'g1', nombre: 'Estudio BDD', miembros: 2, maxMiembros: 20, disponible: true, motivo: null };
  const lleno = { grupoId: 'g2', nombre: 'Capstone', miembros: 5, maxMiembros: 5, disponible: false, motivo: 'El grupo está lleno' };

  it('agrupa los horarios por día y en orden', async () => {
    api.on('GET /companeros/:id/perfil', () => ajeno);
    abrir('/companeros/u2');
    const dias = (await screen.findByRole('heading', { name: 'Disponibilidad horaria' })).closest('section')!;
    expect(within(dias).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
      'Lunes08:00 – 10:00 · 14:00 – 16:00',
      'Miércoles18:00 – 20:00',
    ]);
    expect(screen.getByText('82% de compatibilidad contigo')).toBeInTheDocument();
    expect(screen.getByText('1 asignatura en común')).toBeInTheDocument();
  });

  it('un perfil sin completar lo explica en cada sección', async () => {
    api.on('GET /companeros/:id/perfil', () => ({ ...ajeno, bio: null, asignaturas: [], habilidades: [], disponibilidades: [] }));
    abrir('/companeros/u2');
    expect(await screen.findByText('Este estudiante aún no escribió una descripción.')).toBeInTheDocument();
    expect(screen.getByText('No ha indicado asignaturas.')).toBeInTheDocument();
    expect(screen.getByText('No ha indicado habilidades.')).toBeInTheDocument();
    expect(screen.getByText('No ha indicado horarios disponibles.')).toBeInTheDocument();
  });

  it('abrir mi propia tarjeta lleva a editar mi perfil', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    abrir('/companeros/u1');
    await waitFor(() => expect(rutaActual()).toBe('/perfil?tab=companero'));
  });

  it('un perfil no disponible muestra el motivo', async () => {
    api.on('GET /companeros/:id/perfil', () => apiError(404, 'Este perfil no está disponible'));
    abrir('/companeros/u2');
    expect(await screen.findByText('Este perfil no está disponible')).toBeInTheDocument();
  });

  it('invita al único grupo con cupo, ya seleccionado, sin pedir el correo', async () => {
    api.on('GET /companeros/:id/perfil', () => ajeno);
    api.on('GET /companeros/:id/grupos-invitables', () => [libre, lleno]);
    api.on('POST /companeros/:id/invitaciones', () => null);
    const user = abrir('/companeros/u2');
    await user.click(await screen.findByRole('button', { name: 'Invitar a mi grupo' }));
    const modal = await screen.findByRole('dialog', { name: 'Invitar a Benjamín a un grupo' });
    await waitFor(() => expect(within(modal).getByRole('radio', { name: /Estudio BDD/ })).toBeChecked());
    expect(within(modal).getByRole('radio', { name: /El grupo está lleno/ })).toBeDisabled();
    await user.type(within(modal).getByLabelText(/^Mensaje/), ' ¿Te sumas? ');
    await user.click(within(modal).getByRole('button', { name: 'Enviar invitación' }));
    expect(await screen.findByText(/Invitación enviada a Benjamín Díaz para unirse a Estudio BDD/)).toBeInTheDocument();
    expect(api.ultima('POST /companeros/:id/invitaciones').body).toEqual({ grupoId: 'g1', mensaje: '¿Te sumas?' });
  });

  it('con varios grupos obliga a elegir uno y muestra el rechazo del backend', async () => {
    api.on('GET /companeros/:id/perfil', () => ajeno);
    api.on('GET /companeros/:id/grupos-invitables', () => [libre, { ...libre, grupoId: 'g3', nombre: 'Redes' }]);
    api.on('POST /companeros/:id/invitaciones', () => apiError(409, 'Ya tiene una invitación pendiente'));
    const user = abrir('/companeros/u2');
    await user.click(await screen.findByRole('button', { name: 'Invitar a mi grupo' }));
    const modal = await screen.findByRole('dialog');
    await within(modal).findByRole('radio', { name: /Redes/ });
    await user.click(within(modal).getByRole('button', { name: 'Enviar invitación' }));
    expect(within(modal).getByRole('alert')).toHaveTextContent('Elige el grupo');
    await user.click(within(modal).getByRole('radio', { name: /Redes/ }));
    await user.click(within(modal).getByRole('button', { name: 'Enviar invitación' }));
    await waitFor(() => expect(within(modal).getByRole('alert')).toHaveTextContent('Ya tiene una invitación pendiente'));
  });

  it('sin grupos propios no deja enviar', async () => {
    api.on('GET /companeros/:id/perfil', () => ajeno);
    api.on('GET /companeros/:id/grupos-invitables', () => []);
    const user = abrir('/companeros/u2');
    await user.click(await screen.findByRole('button', { name: 'Invitar a mi grupo' }));
    expect(await screen.findByText(/Aún no perteneces a ningún grupo/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Enviar invitación' })).toBeDisabled();
  });
});

describe('invitaciones recibidas', () => {
  it('aceptar lleva al grupo', async () => {
    api.on('GET /invitaciones', () => [invitacion()]);
    api.on('POST /invitaciones/:id/aceptar', () => ({ grupoId: 'g1', grupoNombre: 'Estudio BDD', estado: 'ACEPTADA' }));
    api.on('GET /grupos/:id', () => grupo());
    api.on('GET /grupos/:id/miembros', () => [miembro()]);
    api.on('GET /grupos/:id/mensajes', () => pagina([mensaje()]));
    const user = abrir('/invitaciones');
    expect(await screen.findByText('“¿Te sumas?”')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Aceptar y unirme' }));
    await waitFor(() => expect(rutaActual()).toBe('/grupos/g1'));
  });

  it('rechazar la quita de la lista y lo confirma', async () => {
    let pendientes = [invitacion()];
    api.on('GET /invitaciones', () => pendientes);
    api.on('POST /invitaciones/:id/rechazar', () => {
      pendientes = [];
      return { grupoId: 'g1', grupoNombre: 'Estudio BDD', estado: 'RECHAZADA' };
    });
    const user = abrir('/invitaciones');
    await user.click(await screen.findByRole('button', { name: 'Rechazar' }));
    expect(await screen.findByText('Rechazaste la invitación a Estudio BDD.')).toBeInTheDocument();
    expect(await screen.findByText('No tienes invitaciones pendientes')).toBeInTheDocument();
  });

  it('no deja aceptar si el grupo se llenó, y muestra los errores', async () => {
    api.on('GET /invitaciones', () => [
      invitacion({ miembros: 20 }),
      invitacion({ id: 'i2', grupoNombre: 'Redes' }),
    ]);
    api.on('POST /invitaciones/:id/aceptar', () => apiError(409, 'El grupo se acaba de llenar'));
    const user = abrir('/invitaciones');
    const botones = await screen.findAllByRole('button', { name: 'Aceptar y unirme' });
    expect(botones[0]).toBeDisabled();
    await user.click(botones[1]);
    expect(await screen.findByRole('alert')).toHaveTextContent('El grupo se acaba de llenar');
  });
});
