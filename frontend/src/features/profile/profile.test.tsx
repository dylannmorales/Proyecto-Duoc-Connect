import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { abrir, elegir } from '@/test/app';
import { estudiante, perfil } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';

describe('datos personales', () => {
  it('guarda nombre, sede y semestre y actualiza la cabecera', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    const user = abrir('/perfil');
    const nombre = await screen.findByLabelText(/^Nombre completo/);
    expect(screen.getByLabelText('Correo institucional')).toBeDisabled();
    api.on('PUT /usuarios/me', () => ({}));
    api.on('GET /usuarios/me', () => ({ ...estudiante, nombre: 'Ana María Soto', semestre: 5 }));
    await user.clear(nombre);
    await user.type(nombre, 'Ana María Soto');
    await elegir(user, /^Sede/, 'Viña del Mar (Viña del Mar)');
    await elegir(user, /^Semestre/, 'Semestre 5');
    await user.click(screen.getByRole('button', { name: 'Guardar cambios' }));

    expect(await screen.findByText('Tus datos se guardaron correctamente.')).toBeInTheDocument();
    expect(api.ultima('PUT /usuarios/me').body).toMatchObject({ nombre: 'Ana María Soto', sedeId: 's2', semestre: 5 });
    expect(screen.getByRole('heading', { name: 'Ana María Soto' })).toBeInTheDocument();
  });

  it('muestra el error del backend', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    api.on('PUT /usuarios/me', () => apiError(400, 'El nombre es muy corto'));
    const user = abrir('/perfil');
    await user.click(await screen.findByRole('button', { name: 'Guardar cambios' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('El nombre es muy corto');
  });

  it('sube la foto de perfil e informa si la rechazan', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    api.on('POST /usuarios/me/foto', () => apiError(400, 'La imagen supera los 2 MB'));
    const user = abrir('/perfil');
    await screen.findByRole('button', { name: 'Cambiar foto de perfil' });
    const selector = document.querySelector<HTMLInputElement>('input[type="file"]')!;
    const foto = new File(['x'], 'yo.png', { type: 'image/png' });
    await user.upload(selector, foto);
    expect(await screen.findByRole('alert')).toHaveTextContent('La imagen supera los 2 MB');

    api.on('POST /usuarios/me/foto', () => ({ ...estudiante, fotoUrl: '/uploads/yo.png' }));
    api.on('GET /usuarios/me', () => ({ ...estudiante, fotoUrl: '/uploads/yo.png' }));
    await user.upload(selector, foto);
    expect(await screen.findByText('Foto de perfil actualizada.')).toBeInTheDocument();
    expect(((api.ultima('POST /usuarios/me/foto').body as FormData).get('file') as File).name).toBe('yo.png');
    expect(screen.getAllByRole('img', { name: 'Ana Soto' }).length).toBeGreaterThan(0);
  });

  it('calcula cuánto falta para completar el perfil', async () => {
    api.on('GET /companeros/perfil', () => perfil({ bio: null }));
    abrir('/perfil');
    // De 5 pasos faltan la foto y la bio.
    await waitFor(() => expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '60'));
  });
});

describe('perfil de compañero', () => {
  it('guarda bio, asignaturas, habilidades con nivel y horarios', async () => {
    api.on('GET /companeros/perfil', () => perfil());
    api.on('PUT /companeros/perfil', () => perfil());
    const user = abrir('/perfil?tab=companero');
    const bio = await screen.findByLabelText('Bio');
    await user.clear(bio);
    await user.type(bio, 'Busco equipo');
    await user.click(await screen.findByRole('button', { name: 'Arquitectura de Software' }));
    await user.click(await screen.findByRole('button', { name: '+ React' }));
    await user.click(within(screen.getByRole('radiogroup', { name: 'Nivel de React' })).getByRole('radio', { name: 'Intermedio' }));
    await user.click(screen.getByRole('button', { name: 'Quitar Java' }));
    await user.click(screen.getByRole('button', { name: '+ Noche' }));
    await user.click(screen.getAllByRole('combobox', { name: 'Día' })[1]);
    await user.click(screen.getByRole('option', { name: 'Jueves' }));
    await user.click(screen.getAllByRole('button', { name: 'Quitar' }).find((b) => b.closest('li'))!);
    await user.click(screen.getByRole('checkbox', { name: /Estoy buscando compañero/ }));
    await user.click(screen.getByRole('button', { name: 'Guardar perfil de compañero' }));

    expect(await screen.findByText(/Tus recomendaciones se recalcularon/)).toBeInTheDocument();
    expect(api.ultima('PUT /companeros/perfil').body).toMatchObject({
      bio: 'Busco equipo',
      buscandoCompanero: false,
      asignaturaIds: ['a1', 'a2'],
      habilidades: [{ habilidadId: 'h2', nivel: 'INTERMEDIO' }],
      disponibilidades: [{ diaSemana: 3, horaInicio: '18:00', horaFin: '22:00' }],
    });
  });

  it('avisa si no se pudo cargar', async () => {
    api.on('GET /companeros/perfil', () => apiError(500, 'Error interno'));
    abrir('/perfil?tab=companero');
    expect(await screen.findByRole('alert')).toHaveTextContent('Error interno');
  });
});
