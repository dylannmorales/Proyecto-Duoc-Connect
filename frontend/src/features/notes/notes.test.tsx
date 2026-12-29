import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { abrir, elegirAsignatura } from '@/test/app';
import { apunte, pagina } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';

const pdf = (nombre = 'resumen_unidad-2.pdf') => new File(['%PDF'], nombre, { type: 'application/pdf' });
const soltar = (file: File) =>
  fireEvent.drop(screen.getByRole('button', { name: /Arrastra tu archivo/ }), { dataTransfer: { files: [file] } });

describe('banco de apuntes', () => {
  it('muestra la valoración, el tamaño y las descargas de cada apunte', async () => {
    api.on('GET /apuntes', () =>
      pagina([
        apunte(),
        apunte({ id: 'ap2', titulo: 'Sin votos', totalValoraciones: 0, tamanoBytes: 3 * 1024 * 1024 }),
        apunte({ id: 'ap3', titulo: 'Pequeño', tamanoBytes: 500 }),
      ]),
    );
    abrir('/apuntes');
    const tarjeta = (await screen.findByRole('link', { name: 'Normalización' })).closest('article')!;
    expect(tarjeta).toHaveTextContent('4.5 (2)');
    expect(tarjeta).toHaveTextContent('2.0 KB');
    expect(within(tarjeta).getByRole('button', { name: 'Descargar · 7' })).toBeInTheDocument();
    expect(screen.getByText('Sin valoraciones')).toBeInTheDocument();
    expect(screen.getByText('3.0 MB')).toBeInTheDocument();
    expect(screen.getByText('500 B')).toBeInTheDocument();
  });

  it('valora un apunte ajeno, pero no uno propio', async () => {
    api.on('GET /apuntes', () => pagina([apunte(), apunte({ id: 'mio', titulo: 'Mi apunte', usuarioId: 'u1' })]));
    api.on('PUT /apuntes/:id/valoracion', () => apunte({ miValoracion: 4 }));
    const user = abrir('/apuntes');
    const ajeno = (await screen.findByRole('link', { name: 'Normalización' })).closest('article')!;
    const propio = screen.getByRole('link', { name: 'Mi apunte' }).closest('article')!;
    expect(within(propio).getByRole('button', { name: '5 estrellas' })).toBeDisabled();
    await user.click(within(ajeno).getByRole('button', { name: '4 estrellas' }));
    await waitFor(() => expect(api.ultima('PUT /apuntes/:id/valoracion')).toMatchObject({ url: '/apuntes/ap1/valoracion', body: { puntuacion: 4 } }));
    await waitFor(() => expect(api.llamadas('GET /apuntes').length).toBeGreaterThan(1));
  });

  it('descarga con el nombre original del archivo', async () => {
    api.on('GET /apuntes', () => pagina([apunte()]));
    api.on('GET /apuntes/:id/descargar', () => new Blob(['%PDF']));
    let nombre = '';
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      nombre = this.download;
    });
    const user = abrir('/apuntes');
    await user.click(await screen.findByRole('button', { name: /^Descargar/ }));
    await waitFor(() => expect(nombre).toBe('normalizacion.pdf'));
  });

  it('muestra los errores al cargar, descargar y valorar', async () => {
    api.on('GET /apuntes', () => pagina([apunte()]));
    api.on('GET /apuntes/:id/descargar', () => apiError(404, 'El archivo ya no existe'));
    api.on('PUT /apuntes/:id/valoracion', () => apiError(409, 'No puedes valorar este apunte'));
    const user = abrir('/apuntes');
    await user.click(await screen.findByRole('button', { name: /^Descargar/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('El archivo ya no existe');
    await user.click(screen.getByRole('button', { name: '1 estrella' }));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('No puedes valorar este apunte'));
  });

  it('avisa si no se pudo cargar la lista', async () => {
    api.on('GET /apuntes', () => apiError(500, 'Error interno'));
    abrir('/apuntes');
    expect(await screen.findByRole('alert')).toHaveTextContent('Error interno');
    expect(screen.queryByText(/No se encontraron apuntes/)).not.toBeInTheDocument();
  });
});

describe('subir un apunte', () => {
  it('propone el título según el archivo y envía el formulario completo', async () => {
    api.on('GET /apuntes', () => pagina([]));
    api.on('POST /apuntes', () => apunte());
    const user = abrir('/apuntes');
    await user.click(await screen.findByRole('button', { name: 'Subir apunte' }));
    const modal = await screen.findByRole('dialog', { name: 'Subir apunte' });
    const archivo = pdf();
    soltar(archivo);
    expect(within(modal).getByLabelText(/^Título/)).toHaveValue('resumen unidad 2');
    await user.type(within(modal).getByLabelText(/^Descripción/), 'Para la prueba');
    await elegirAsignatura(user, modal, 'Bases de Datos');
    await user.click(within(modal).getByRole('button', { name: 'Subir apunte' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const enviado = api.ultima('POST /apuntes').body as FormData;
    expect(Object.fromEntries(enviado.entries())).toMatchObject({
      titulo: 'resumen unidad 2',
      descripcion: 'Para la prueba',
      carreraId: 'c1',
      asignaturaId: 'a1',
    });
    expect((enviado.get('file') as File).name).toBe('resumen_unidad-2.pdf');
  });

  it('señala cada campo que falta y no envía nada', async () => {
    api.on('GET /apuntes', () => pagina([]));
    const user = abrir('/apuntes');
    await user.click(await screen.findByRole('button', { name: 'Subir el primero' }));
    const modal = await screen.findByRole('dialog');
    await user.click(within(modal).getByRole('button', { name: 'Subir apunte' }));
    expect(within(modal).getByText('Escribe un título para el apunte')).toBeInTheDocument();
    expect(within(modal).getByText('Elige la asignatura del apunte')).toBeInTheDocument();
    expect(within(modal).getByText('Adjunta el PDF del apunte')).toBeInTheDocument();
    expect(api.llamadas('POST /apuntes')).toHaveLength(0);
  });

  it('si el backend lo rechaza, conserva el formulario y explica por qué', async () => {
    api.on('GET /apuntes', () => pagina([]));
    api.on('POST /apuntes', () => apiError(400, 'El archivo no es un PDF válido'));
    const user = abrir('/apuntes');
    await user.click(await screen.findByRole('button', { name: 'Subir apunte' }));
    const modal = await screen.findByRole('dialog');
    soltar(pdf('clase.pdf'));
    await elegirAsignatura(user, modal, 'Bases de Datos');
    await user.click(within(modal).getByRole('button', { name: 'Subir apunte' }));
    expect(await within(modal).findByRole('alert')).toHaveTextContent('El archivo no es un PDF válido');
    expect(within(modal).getByLabelText(/^Título/)).toHaveValue('clase');
  });
});

describe('detalle y compartir', () => {
  it('comparte el apunte por correo con un mensaje', async () => {
    api.on('GET /apuntes/:id', () => apunte());
    api.on('POST /apuntes/:id/compartir', () => [{ email: 'carla@duocuc.cl', estado: 'ENVIADA', mensaje: 'Enviado' }]);
    const user = abrir('/apuntes/ap1');
    await user.click(await screen.findByRole('button', { name: 'Compartir' }));
    const modal = await screen.findByRole('dialog', { name: /Normalización/ });
    await user.type(within(modal).getByLabelText('Agregar personas'), 'carla@duocuc.cl,');
    await user.type(within(modal).getByLabelText(/^Mensaje/), ' Te sirve ');
    await user.click(within(modal).getByRole('button', { name: 'Enviar' }));
    expect(await within(modal).findByText('Enviado')).toBeInTheDocument();
    expect(api.ultima('POST /apuntes/:id/compartir').body).toEqual({ emails: ['carla@duocuc.cl'], mensaje: 'Te sirve' });
    const gmail = new URL(within(modal).getByRole('link', { name: 'Gmail' }).getAttribute('href')!);
    expect(gmail.searchParams.get('body')).toContain('/apuntes/ap1');
  });

  it('no permite enviar a correos que no son de Duoc y muestra el error del envío', async () => {
    api.on('GET /apuntes/:id', () => apunte());
    api.on('POST /apuntes/:id/compartir', () => apiError(503, 'Correo no disponible'));
    const user = abrir('/apuntes/ap1');
    await user.click(await screen.findByRole('button', { name: 'Compartir' }));
    await user.type(screen.getByLabelText('Agregar personas'), 'x@gmail.com,');
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Quitar x@gmail.com' }));
    await user.type(screen.getByLabelText('Agregar personas'), 'carla@duocuc.cl,');
    await user.click(screen.getByRole('button', { name: 'Enviar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Correo no disponible');
  });

  it('un apunte que no existe ofrece volver al banco', async () => {
    api.on('GET /apuntes/:id', () => apiError(404, 'Apunte no encontrado'));
    abrir('/apuntes/ap1');
    expect(await screen.findByText('Apunte no encontrado')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir al banco de apuntes' })).toHaveAttribute('href', '/apuntes');
  });
});

