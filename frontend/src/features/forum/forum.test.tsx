import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { abrir, elegir, elegirAsignatura, rutaActual } from '@/test/app';
import { pagina, pregunta, respuesta } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';

describe('lista del foro', () => {
  it('filtra por estado y ordena por votos', async () => {
    api.on('GET /foro/preguntas', () => pagina([pregunta({ resuelta: true, imagenUrl: '/uploads/x.png' })]));
    const user = abrir('/foro');
    const tarjeta = await screen.findByRole('link', { name: /Cómo optimizo esta consulta/ });
    expect(tarjeta).toHaveAttribute('href', '/foro/p1');
    expect(tarjeta).toHaveTextContent('Resuelta');
    expect(tarjeta).toHaveTextContent('Con imagen');
    await elegir(user, /^Estado/, 'Sin resolver');
    await elegir(user, /^Ordenar por/, 'Más votadas');
    await waitFor(() => expect(api.ultima('GET /foro/preguntas').query).toMatchObject({ estado: 'ABIERTAS', orden: 'votos', page: 0 }));
  });

  it('avisa cuando no se pueden cargar las preguntas', async () => {
    api.on('GET /foro/preguntas', () => apiError(500, 'Error interno'));
    abrir('/foro');
    expect(await screen.findByRole('alert')).toHaveTextContent('Error interno');
  });
});

describe('hacer una pregunta', () => {
  async function abrirFormulario() {
    api.on('GET /foro/preguntas', () => pagina([]));
    const user = abrir('/foro');
    await user.click(await screen.findByRole('button', { name: 'Hacer una pregunta' }));
    return { user, modal: await screen.findByRole('dialog', { name: 'Hacer una pregunta' }) };
  }

  it('exige título, detalle y asignatura', async () => {
    const { user, modal } = await abrirFormulario();
    await user.type(within(modal).getByLabelText(/^Título/), 'CORS');
    await user.type(within(modal).getByLabelText(/^Detalle/), 'ayuda');
    await user.click(within(modal).getByRole('button', { name: 'Publicar pregunta' }));
    expect(within(modal).getByText('Escribe un título de al menos 5 caracteres')).toBeInTheDocument();
    expect(within(modal).getByText('Explica tu duda con al menos 10 caracteres')).toBeInTheDocument();
    expect(within(modal).getByText('Elige la asignatura o marca "Temática general"')).toBeInTheDocument();
    expect(api.llamadas('POST /foro/preguntas')).toHaveLength(0);
  });

  it('una pregunta general no lleva asignatura y puede incluir una imagen', async () => {
    const { user, modal } = await abrirFormulario();
    api.on('POST /foro/preguntas', () => pregunta({ id: 'p9' }));
    api.on('GET /foro/preguntas/:id', () => pregunta({ id: 'p9' }));
    await user.type(within(modal).getByLabelText(/^Título/), '¿Cuándo es la práctica?');
    await user.type(within(modal).getByLabelText(/^Detalle/), 'Necesito saber los plazos');
    await user.click(within(modal).getByRole('switch', { name: /Temática general/ }));
    expect(within(modal).queryByRole('combobox', { name: /^Asignatura/ })).not.toBeInTheDocument();
    fireEvent.drop(within(modal).getByRole('button', { name: /Arrastra tu archivo/ }), {
      dataTransfer: { files: [new File(['x'], 'captura.png', { type: 'image/png' })] },
    });
    await user.click(within(modal).getByRole('button', { name: 'Publicar pregunta' }));

    await waitFor(() => expect(rutaActual()).toBe('/foro/p9'));
    const enviado = api.ultima('POST /foro/preguntas').body as FormData;
    expect(enviado.get('tematicaGeneral')).toBe('true');
    expect(enviado.has('asignaturaId')).toBe(false);
    expect((enviado.get('imagen') as File).name).toBe('captura.png');
  });

  it('muestra el error del backend sin cerrar el formulario', async () => {
    const { user, modal } = await abrirFormulario();
    api.on('POST /foro/preguntas', () => apiError(429, 'Espera un momento antes de volver a preguntar'));
    await user.type(within(modal).getByLabelText(/^Título/), '¿Cómo uso CORS?');
    await user.type(within(modal).getByLabelText(/^Detalle/), 'Me da error en el navegador');
    await elegirAsignatura(user, modal, 'Arquitectura de Software');
    await user.click(within(modal).getByRole('button', { name: 'Publicar pregunta' }));
    expect(await within(modal).findByRole('alert')).toHaveTextContent('Espera un momento');
    expect((api.ultima('POST /foro/preguntas').body as FormData).get('asignaturaId')).toBe('a2');
  });
});

describe('detalle de una pregunta', () => {
  it('el autor acepta una solución pero no vota su propia pregunta', async () => {
    let aceptada = false;
    api.on('GET /foro/preguntas/:id', () => pregunta({ resuelta: aceptada, respuestas: [respuesta({ aceptada })] }));
    api.on('POST /foro/respuestas/:id/aceptar', () => {
      aceptada = true;
      return respuesta({ aceptada });
    });
    const user = abrir('/foro/p1');
    expect(await screen.findByTitle('No puedes votar tu propia pregunta')).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Aceptar como solución' }));
    expect(await screen.findByText(/Solución aceptada/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Quitar como solución' })).toBeInTheDocument();
  });

  it('otro estudiante vota la pregunta y las respuestas, pero no acepta soluciones ni vota la suya', async () => {
    api.on('GET /foro/preguntas/:id', () =>
      pregunta({ usuarioId: 'u9', respuestas: [respuesta({ id: 'r1' }), respuesta({ id: 'r2', usuarioId: 'u1' })] }),
    );
    api.on('POST /foro/preguntas/:id/votos', () => ({ votos: 4, votado: true }));
    api.on('POST /foro/respuestas/:id/votos', () => ({ votos: 2, votado: true }));
    const user = abrir('/foro/p1');
    const botones = await screen.findAllByRole('button', { name: 'Votar' });
    await user.click(botones[0]);
    await user.click(botones[1]);
    expect(botones[2]).toBeDisabled();
    await waitFor(() => expect(api.llamadas('POST /foro/preguntas/:id/votos')).toHaveLength(1));
    await waitFor(() => expect(api.ultima('POST /foro/respuestas/:id/votos').url).toBe('/foro/respuestas/r1/votos'));
    expect(screen.queryByRole('button', { name: 'Aceptar como solución' })).not.toBeInTheDocument();
  });

  it('publica una respuesta y limpia el texto; si falla, lo conserva', async () => {
    api.on('GET /foro/preguntas/:id', () => pregunta());
    api.on('POST /foro/preguntas/:id/respuestas', () => apiError(500, 'Error interno'));
    const user = abrir('/foro/p1');
    const caja = await screen.findByLabelText('Tu respuesta');
    await user.type(caja, ' Usa EXPLAIN ');
    await user.click(screen.getByRole('button', { name: 'Publicar respuesta' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Error interno');
    expect(caja).toHaveValue(' Usa EXPLAIN ');

    api.on('POST /foro/preguntas/:id/respuestas', () => respuesta());
    await user.click(screen.getByRole('button', { name: 'Publicar respuesta' }));
    await waitFor(() => expect(caja).toHaveValue(''));
    expect(api.ultima('POST /foro/preguntas/:id/respuestas').body).toEqual({ contenido: 'Usa EXPLAIN' });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('una pregunta que no existe ofrece volver al foro', async () => {
    api.on('GET /foro/preguntas/:id', () => apiError(404, 'Pregunta no encontrada'));
    abrir('/foro/p1');
    expect(await screen.findByText('Pregunta no encontrada')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir al foro' })).toHaveAttribute('href', '/foro');
  });
});
