import { act, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { abrir, rutaActual } from '@/test/app';
import { grupo, mensaje, miembro, pagina } from '@/test/datos';
import { api, apiError, conMensaje } from '@/test/fakeApi';
import { FakeClient } from '@/test/fakeStomp';

const otro = miembro({ usuarioId: 'u2', nombre: 'Benjamín Díaz', email: 'benjamin@duocuc.cl', rol: 'MIEMBRO', joinedAt: '2026-05-10T10:00:00Z' });
const antiguo = miembro({ usuarioId: 'u3', nombre: 'Carla Pérez', email: 'carla@duocuc.cl', rol: 'MIEMBRO', joinedAt: '2026-05-05T10:00:00Z' });

function simularDetalle({ g = grupo(), miembros = [miembro(), otro], mensajes = [mensaje()] } = {}) {
  api.on('GET /grupos/:id', () => g);
  api.on('GET /grupos/:id/miembros', () => miembros);
  api.on('GET /grupos/:id/mensajes', () => pagina(mensajes));
}

describe('lista de grupos', () => {
  it('distingue los grupos propios de los que puedo unirme', async () => {
    api.on('GET /grupos', () =>
      pagina([
        grupo(),
        grupo({ id: 'g2', nombre: 'Club de Algoritmos', esMiembro: false, rolEnGrupo: null, creadorId: 'u2', privado: true }),
      ]),
    );
    abrir('/grupos');
    const propio = (await screen.findByRole('heading', { name: 'Estudio BDD' })).closest('article')!;
    const ajeno = screen.getByRole('heading', { name: 'Club de Algoritmos' }).closest('article')!;
    expect(within(propio).getByRole('link', { name: 'Entrar' })).toHaveAttribute('href', '/grupos/g1');
    expect(within(propio).getByRole('button', { name: 'Editar Estudio BDD' })).toBeInTheDocument();
    expect(within(ajeno).getByRole('button', { name: 'Unirse' })).toBeInTheDocument();
    expect(within(ajeno).getByText('Privado')).toBeInTheDocument();
    expect(within(ajeno).queryByRole('button', { name: /Editar/ })).not.toBeInTheDocument();
  });

  it('busca con lo que se escribe y vuelve a la primera página', async () => {
    api.on('GET /grupos', ({ query }) => pagina([grupo({ nombre: `Página ${query.page}` })], { totalPages: 2, last: query.page === 1 }));
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Siguiente' }));
    expect(await screen.findByText('Página 2 de 2')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole('button', { name: 'Siguiente' })).toBeDisabled());

    await user.type(screen.getByLabelText('Buscar'), 'bases');
    await waitFor(() => expect(api.ultima('GET /grupos').query).toMatchObject({ q: 'bases', page: 0 }));
  });

  it('crea un grupo privado, invita por correo y abre su página', async () => {
    api.on('GET /grupos', () => pagina([]));
    simularDetalle({ g: grupo({ id: 'g9', nombre: 'Capstone' }) });
    api.on('POST /grupos', () => grupo({ id: 'g9', nombre: 'Capstone' }));
    api.on('POST /grupos/:id/invitaciones', () => [
      { email: 'benjamin@duocuc.cl', estado: 'ENVIADA', mensaje: 'Enviada' },
      { email: 'carla@duocuc.cl', estado: 'YA_ES_MIEMBRO', mensaje: 'Ya es miembro' },
    ]);
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Crear grupo' }));
    const modal = await screen.findByRole('dialog', { name: 'Crear grupo de estudio' });
    await user.type(within(modal).getByLabelText(/^Nombre del grupo/), '  Capstone ');
    await user.click(within(modal).getByRole('radio', { name: '10' }));
    await user.click(within(modal).getByRole('switch', { name: /Grupo privado/ }));
    await user.type(within(modal).getByLabelText('Agregar personas'), 'benjamin@duocuc.cl,carla@duocuc.cl,');
    await user.click(within(modal).getByRole('button', { name: 'Crear e invitar' }));

    await waitFor(() => expect(rutaActual()).toBe('/grupos/g9'));
    expect(api.ultima('POST /grupos').body).toEqual({ nombre: 'Capstone', carreraId: 'c1', maxMiembros: 10, privado: true });
    expect(api.ultima('POST /grupos/:id/invitaciones').body).toEqual({ emails: ['benjamin@duocuc.cl', 'carla@duocuc.cl'] });
    expect(await screen.findByText('1 invitación enviada por correo · 1 ya era miembro.')).toBeInTheDocument();
  });

  it('avisa que el grupo se creó aunque falle el envío de invitaciones', async () => {
    api.on('GET /grupos', () => pagina([]));
    simularDetalle();
    api.on('POST /grupos', () => grupo());
    api.on('POST /grupos/:id/invitaciones', () => apiError(503, 'Correo no disponible'));
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Crear grupo' }));
    await user.type(await screen.findByLabelText(/^Nombre del grupo/), 'Estudio BDD');
    await user.type(screen.getByLabelText('Agregar personas'), 'benjamin@duocuc.cl,');
    await user.click(screen.getByRole('button', { name: 'Crear e invitar' }));
    expect(await screen.findByText(/El grupo se creó, pero no se pudieron enviar.*Correo no disponible/)).toBeInTheDocument();
  });

  it('no envía el formulario sin nombre ni con correos externos', async () => {
    api.on('GET /grupos', () => pagina([]));
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Crear grupo' }));
    const modal = await screen.findByRole('dialog');
    await user.click(within(modal).getByRole('button', { name: 'Crear grupo' }));
    expect(within(modal).getByText('Ponle un nombre al grupo')).toBeInTheDocument();
    await user.type(within(modal).getByLabelText(/^Nombre del grupo/), 'Capstone');
    await user.type(within(modal).getByLabelText('Agregar personas'), 'ana@gmail.com,');
    await user.click(within(modal).getByRole('button', { name: 'Crear e invitar' }));
    expect(within(modal).getByRole('alert')).toHaveTextContent('Revisa los correos');
    expect(api.llamadas('POST /grupos')).toHaveLength(0);
  });

  it('al editar no deja bajar el máximo de los integrantes actuales', async () => {
    api.on('GET /grupos', () => pagina([grupo({ miembrosActuales: 12 })]));
    api.on('PUT /grupos/:id', () => grupo({ nombre: 'Estudio BDD II' }));
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Editar Estudio BDD' }));
    const modal = await screen.findByRole('dialog', { name: 'Editar grupo de estudio' });
    expect(within(modal).getByRole('radio', { name: '10' })).toBeDisabled();
    expect(within(modal).getByRole('radio', { name: '15' })).toBeEnabled();
    const nombre = within(modal).getByLabelText(/^Nombre del grupo/);
    await user.clear(nombre);
    await user.type(nombre, 'Estudio BDD II');
    await user.click(within(modal).getByRole('button', { name: 'Guardar cambios' }));
    expect(await screen.findByText('Grupo actualizado.')).toBeInTheDocument();
    expect(api.ultima('PUT /grupos/:id').body).toMatchObject({ nombre: 'Estudio BDD II', maxMiembros: 20 });
  });
});

describe('unirse a un grupo', () => {
  const ajeno = grupo({ esMiembro: false, rolEnGrupo: null, creadorId: 'u2', privado: true, codigoInvitacion: null });

  it('un grupo privado de la lista pide el código', async () => {
    api.on('GET /grupos', () => pagina([ajeno]));
    simularDetalle();
    api.on('POST /grupos/:id/unirse', () => grupo());
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Unirse' }));
    await user.type(screen.getByLabelText(/^Código de invitación/), 'abc123');
    await user.click(screen.getAllByRole('button', { name: 'Unirse' }).pop()!);
    await waitFor(() => expect(rutaActual()).toBe('/grupos/g1'));
    expect(api.ultima('POST /grupos/:id/unirse').body).toEqual({ codigoInvitacion: 'ABC123' });
  });

  it('con un código muestra el grupo antes de unirse', async () => {
    api.on('GET /grupos', () => pagina([]));
    simularDetalle();
    api.on('GET /grupos/codigo/:codigo', ({ params }) =>
      params.codigo === 'ABC123' ? ajeno : apiError(404, 'Código inválido o grupo no encontrado'),
    );
    api.on('POST /grupos/unirse-por-codigo', () => grupo());
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Unirse con código' }));
    const codigo = screen.getByLabelText(/^Código de invitación/);
    await user.type(codigo, 'mal');
    await user.click(screen.getByRole('button', { name: 'Buscar grupo' }));
    expect(await screen.findByText('Código inválido o grupo no encontrado')).toBeInTheDocument();

    await user.clear(codigo);
    await user.type(codigo, 'abc123');
    await user.click(screen.getByRole('button', { name: 'Buscar grupo' }));
    expect(await screen.findByText('Estudio BDD')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Unirse al grupo' }));
    await waitFor(() => expect(rutaActual()).toBe('/grupos/g1'));
    expect(api.ultima('POST /grupos/unirse-por-codigo').body).toEqual({ codigoInvitacion: 'ABC123' });
  });

  it('si el grupo se llenó antes de unirse con el código, lo avisa en la ventana', async () => {
    api.on('GET /grupos', () => pagina([]));
    api.on('GET /grupos/codigo/:codigo', () => ajeno);
    api.on('POST /grupos/unirse-por-codigo', () => apiError(409, 'El grupo está lleno'));
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Unirse con código' }));
    await user.type(screen.getByLabelText(/^Código de invitación/), 'abc123');
    await user.click(screen.getByRole('button', { name: 'Buscar grupo' }));
    await user.click(await screen.findByRole('button', { name: 'Unirse al grupo' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('El grupo está lleno');
    expect(screen.getByRole('button', { name: 'Unirse al grupo' })).toBeEnabled();
    expect(rutaActual()).toBe('/grupos');
  });

  it('si el grupo se llenó al unirse desde la lista, lo avisa en la ventana y no al volver a abrirla', async () => {
    api.on('GET /grupos', () => pagina([{ ...ajeno, privado: false }]));
    api.on('POST /grupos/:id/unirse', () => apiError(409, 'El grupo está lleno'));
    const user = abrir('/grupos');
    await user.click(await screen.findByRole('button', { name: 'Unirse' }));
    const ventana = screen.getByRole('heading', { name: 'Unirse a Estudio BDD' }).parentElement!;
    await user.click(within(ventana).getByRole('button', { name: 'Unirse' }));
    expect(await within(ventana).findByRole('alert')).toHaveTextContent('El grupo está lleno');
    await user.click(within(ventana).getByRole('button', { name: 'Cancelar' }));
    await user.click(screen.getByRole('button', { name: 'Unirse' }));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('el vínculo de invitación une al grupo', async () => {
    simularDetalle();
    api.on('GET /grupos/codigo/:codigo', () => ajeno);
    api.on('POST /grupos/unirse-por-codigo', () => grupo());
    const user = abrir('/grupos/unirse/ABC123');
    await user.click(await screen.findByRole('button', { name: 'Unirme al grupo' }));
    await waitFor(() => expect(rutaActual()).toBe('/grupos/g1'));
  });

  it('el vínculo de un grupo lleno no deja unirse y el de uno inexistente lo explica', async () => {
    api.on('GET /grupos/codigo/:codigo', () => ({ ...ajeno, miembrosActuales: 20 }));
    abrir('/grupos/unirse/ABC123');
    expect(await screen.findByRole('button', { name: 'El grupo está lleno' })).toBeDisabled();
  });

  it('un vínculo inválido muestra el motivo', async () => {
    api.on('GET /grupos/codigo/:codigo', () => apiError(404, 'La invitación ya no existe'));
    abrir('/grupos/unirse/XXX');
    expect(await screen.findByRole('alert')).toHaveTextContent('La invitación ya no existe');
  });
});

describe('detalle del grupo', () => {
  it('quien no es integrante no ve el chat', async () => {
    simularDetalle({ g: grupo({ esMiembro: false, rolEnGrupo: null }) });
    abrir('/grupos/g1');
    expect(await screen.findByText('Aún no eres parte de este grupo')).toBeInTheDocument();
    expect(api.llamadas('GET /grupos/:id/mensajes')).toHaveLength(0);
  });

  it('un grupo que no existe lo dice', async () => {
    api.on('GET /grupos/:id', () => apiError(404, 'Grupo no encontrado'));
    abrir('/grupos/g1');
    expect(await screen.findByText('Grupo no encontrado')).toBeInTheDocument();
  });

  it('al salir, el administrador sabe quién lo reemplaza: el integrante más antiguo', async () => {
    simularDetalle({ miembros: [miembro(), otro, antiguo] });
    api.on('GET /grupos', () => pagina([]));
    api.on('DELETE /grupos/:id/salir', () =>
      conMensaje({ grupoEliminado: false, nuevoAdministrador: 'Carla Pérez' }, 'Saliste del grupo'),
    );
    const user = abrir('/grupos/g1');
    await user.click(await screen.findByRole('button', { name: 'Salir del grupo' }));
    const dialogo = await screen.findByRole('alertdialog');
    expect(await within(dialogo).findByText('Carla Pérez')).toBeInTheDocument();
    await user.click(within(dialogo).getByRole('button', { name: 'Salir del grupo' }));
    expect(await screen.findByText('Saliste del grupo. Carla Pérez es ahora el administrador.')).toBeInTheDocument();
    expect(rutaActual()).toBe('/grupos');
  });

  it('advierte al último integrante que el grupo se eliminará, y muestra el error si falla', async () => {
    simularDetalle({ miembros: [miembro()] });
    api.on('DELETE /grupos/:id/salir', () => apiError(500, 'No se pudo salir'));
    const user = abrir('/grupos/g1');
    await user.click(await screen.findByRole('button', { name: 'Salir del grupo' }));
    expect(await screen.findByText(/eliminarán de forma permanente/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Salir y eliminar grupo' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo salir');
    expect(rutaActual()).toBe('/grupos/g1');
  });

  it('comparte el grupo por correo y muestra quién tiene acceso', async () => {
    simularDetalle();
    api.on('POST /grupos/:id/invitaciones', () => [{ email: 'carla@duocuc.cl', estado: 'ENVIADA', mensaje: 'Invitación enviada' }]);
    const user = abrir('/grupos/g1');
    await user.click(await screen.findByRole('button', { name: 'Compartir' }));
    const modal = await screen.findByRole('dialog', { name: /Compartir/ });
    expect(await within(modal).findByText('benjamin@duocuc.cl')).toBeInTheDocument();
    expect(within(modal).getByText('(tú)')).toBeInTheDocument();
    const gmail = new URL(within(modal).getByRole('link', { name: 'Gmail' }).getAttribute('href')!);
    expect(gmail.searchParams.get('body')).toContain('/grupos/unirse/ABC123');

    await user.type(within(modal).getByLabelText('Invitar por correo institucional'), 'carla@duocuc.cl,');
    await user.click(within(modal).getByRole('button', { name: 'Enviar invitación' }));
    expect(await within(modal).findByText('Invitación enviada')).toBeInTheDocument();
    await user.click(within(modal).getByRole('button', { name: 'Listo' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('el creador edita el grupo desde su página', async () => {
    simularDetalle();
    api.on('PUT /grupos/:id', () => grupo({ nombre: 'Nuevo nombre' }));
    const user = abrir('/grupos/g1');
    await user.click(await screen.findByRole('button', { name: 'Editar' }));
    await user.click(await screen.findByRole('button', { name: 'Guardar cambios' }));
    expect(await screen.findByRole('heading', { name: 'Nuevo nombre' })).toBeInTheDocument();
    expect(screen.getByText('Grupo actualizado.')).toBeInTheDocument();
  });
});

describe('chat del grupo', () => {
  async function abrirChat(mensajes = [mensaje()]) {
    simularDetalle({ mensajes });
    const user = abrir('/grupos/g1');
    const caja = await screen.findByPlaceholderText('Escribe un mensaje...');
    return { user, caja, socket: () => FakeClient.ultimo! };
  }

  it('ordena los mensajes por fecha y marca los propios', async () => {
    await abrirChat([
      mensaje({ id: 'm2', contenido: 'segundo', usuarioId: 'u1', createdAt: '2026-05-04T16:00:00Z' }),
      mensaje({ id: 'm1', contenido: 'primero', createdAt: '2026-05-04T15:00:00Z' }),
    ]);
    const primero = await screen.findByText('primero');
    const segundo = screen.getByText('segundo');
    expect(primero.compareDocumentPosition(segundo) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByText('Tú')).toBeInTheDocument();
  });

  it('recibe mensajes en vivo sin duplicarlos', async () => {
    const { socket } = await abrirChat([]);
    expect(screen.getByText('Sin tiempo real')).toBeInTheDocument();
    act(() => socket().conectar());
    expect(screen.getByText('En vivo')).toBeInTheDocument();
    expect(socket().connectHeaders.Authorization).toBe(`Bearer ${localStorage.getItem('accessToken')}`);

    const cuerpo = JSON.stringify(mensaje({ id: 'm5', contenido: 'llegó en vivo' }));
    act(() => socket().recibir('/topic/grupos/g1', cuerpo));
    act(() => socket().recibir('/topic/grupos/g1', cuerpo));
    expect(screen.getAllByText('llegó en vivo')).toHaveLength(1);

    act(() => socket().recibir('/topic/grupos/g1', 'esto no es json'));
    expect(screen.getByRole('alert')).toHaveTextContent('No se pudo procesar un mensaje entrante');
    act(() => socket().cortar());
    expect(screen.getByText('Sin tiempo real')).toBeInTheDocument();
  });

  it('envía el mensaje, lo muestra una vez y limpia la caja', async () => {
    const { user, caja } = await abrirChat([]);
    api.on('POST /grupos/:id/mensajes', () => mensaje({ id: 'm7', usuarioId: 'u1', contenido: 'Nos juntamos a las 6' }));
    await user.type(caja, '  Nos juntamos a las 6 {Enter}');
    expect(await screen.findByText('Nos juntamos a las 6')).toBeInTheDocument();
    expect(api.ultima('POST /grupos/:id/mensajes').body).toEqual({ contenido: 'Nos juntamos a las 6' });
    await waitFor(() => expect(caja).toHaveValue(''));
  });

  it('no envía mensajes en blanco', async () => {
    const { user, caja } = await abrirChat();
    await user.type(caja, '   {Enter}');
    expect(api.llamadas('POST /grupos/:id/mensajes')).toHaveLength(0);
  });

  it('si la API falla usa el canal en vivo como respaldo', async () => {
    const { user, caja, socket } = await abrirChat();
    api.on('POST /grupos/:id/mensajes', () => apiError(503, 'Servicio no disponible'));
    act(() => socket().conectar());
    await user.type(caja, 'hola{Enter}');
    await waitFor(() =>
      expect(socket().publicados).toEqual([{ destination: '/app/grupos/g1/mensajes', body: '{"contenido":"hola"}' }]),
    );
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('si fallan ambos canales conserva lo escrito y muestra el error', async () => {
    const { user, caja } = await abrirChat();
    api.on('POST /grupos/:id/mensajes', () => apiError(503, 'Servicio no disponible'));
    await user.type(caja, 'hola{Enter}');
    expect(await screen.findByRole('alert')).toHaveTextContent('Servicio no disponible');
    expect(caja).toHaveValue('hola');
  });
});
