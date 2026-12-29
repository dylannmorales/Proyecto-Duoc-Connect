import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { abrir, crearToken, elegir, iniciarSesion, rutaActual } from '@/test/app';
import { administrador, estudiante, pagina } from '@/test/datos';
import { api, apiError } from '@/test/fakeApi';

const sesion = (user = estudiante) => ({
  accessToken: crearToken(3600),
  refreshToken: 'refresh-1',
  tokenType: 'Bearer',
  expiresIn: 3600,
  user,
});

describe('inicio de sesión', () => {
  it('entra, guarda la sesión y vuelve a la página que se quería abrir', async () => {
    api.on('POST /auth/login', () => sesion());
    api.on('GET /grupos', () => pagina([]));
    const user = abrir('/grupos', { usuario: null });

    await waitFor(() => expect(rutaActual()).toBe('/login'));
    await waitFor(() => expect(api.llamadas('GET /auth/form-token')).toHaveLength(1));
    await user.type(screen.getByLabelText(/^Correo institucional/), 'ana.soto@duocuc.cl');
    await user.type(screen.getByLabelText(/^Contraseña/), 'Clave1234');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    await waitFor(() => expect(rutaActual()).toBe('/grupos'));
    expect(api.ultima('POST /auth/login').body).toEqual({
      email: 'ana.soto@duocuc.cl',
      password: 'Clave1234',
      securityToken: 'token-formulario',
    });
    expect(localStorage.getItem('refreshToken')).toBe('refresh-1');
  });

  it('muestra el error y pide un nuevo token de formulario si las credenciales fallan', async () => {
    api.on('POST /auth/login', () => apiError(401, 'Credenciales inválidas'));
    const user = abrir('/login', { usuario: null });
    await user.type(await screen.findByLabelText(/^Correo institucional/), 'ana.soto@duocuc.cl');
    await user.type(screen.getByLabelText(/^Contraseña/), 'mala');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Credenciales inválidas');
    expect(rutaActual()).toBe('/login');
    expect(localStorage.getItem('accessToken')).toBeNull();
    await waitFor(() => expect(api.llamadas('GET /auth/form-token')).toHaveLength(2));
  });
});

describe('registro', () => {
  it('envía los datos elegidos y deja la sesión iniciada', async () => {
    api.on('POST /auth/register', () => sesion());
    const user = abrir('/registro', { usuario: null });
    await user.type(await screen.findByLabelText(/^Nombre completo/), 'Ana Soto');
    await user.type(screen.getByLabelText(/^Correo institucional/), 'ana.soto@duocuc.cl');
    await user.type(screen.getByLabelText(/^Contraseña/), 'Clave1234');
    await elegir(user, /^Carrera/, 'Ingeniería en Informática');
    await elegir(user, /^Sede/, 'Maipú (Santiago)');
    await elegir(user, /^Semestre/, 'Semestre 4');
    await user.click(screen.getByRole('button', { name: 'Crear cuenta' }));

    expect(await screen.findByText(/Hola, Ana/)).toBeInTheDocument();
    expect(api.ultima('POST /auth/register').body).toEqual({
      nombre: 'Ana Soto',
      email: 'ana.soto@duocuc.cl',
      password: 'Clave1234',
      carreraId: 'c1',
      sedeId: 's1',
      semestre: 4,
      securityToken: 'token-formulario',
    });
  });

  it('muestra los errores de validación del backend', async () => {
    api.on('POST /auth/register', () =>
      apiError(400, 'Datos inválidos', [{ field: 'email', message: 'Solo se permiten correos @duocuc.cl' }]),
    );
    const user = abrir('/registro', { usuario: null });
    await user.type(await screen.findByLabelText(/^Nombre completo/), 'Ana');
    await user.type(screen.getByLabelText(/^Correo institucional/), 'ana@gmail.com');
    await user.type(screen.getByLabelText(/^Contraseña/), 'Clave1234');
    await elegir(user, /^Carrera/, 'Ingeniería en Informática');
    await elegir(user, /^Sede/, 'Maipú (Santiago)');
    await user.click(screen.getByRole('button', { name: 'Crear cuenta' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Solo se permiten correos @duocuc.cl');
  });
});

describe('recuperar contraseña', () => {
  it('pide el enlace por correo', async () => {
    api.on('POST /auth/forgot-password', () => ({ message: 'Si el correo existe, te enviamos un enlace' }));
    const user = abrir('/olvide-contrasena', { usuario: null });
    await user.type(await screen.findByLabelText(/^Correo institucional/), 'ana.soto@duocuc.cl');
    await user.click(screen.getByRole('button', { name: 'Enviar enlace' }));
    expect(await screen.findByRole('status')).toHaveTextContent('te enviamos un enlace');
  });

  async function cambiar(ruta: string, clave: string, confirmacion: string) {
    const user = abrir(ruta, { usuario: null });
    await user.type(await screen.findByLabelText(/^Nueva contraseña/), clave);
    await user.type(screen.getByLabelText(/^Confirmar contraseña/), confirmacion);
    await user.click(screen.getByRole('button', { name: 'Guardar contraseña' }));
  }

  it('no llama al backend si las contraseñas no coinciden', async () => {
    await cambiar('/recuperar-contrasena?token=abc', 'Clave1234', 'Clave9999');
    expect(await screen.findByRole('alert')).toHaveTextContent('Las contraseñas no coinciden');
    expect(api.llamadas('POST /auth/reset-password')).toHaveLength(0);
  });

  it('no llama al backend si el enlace no trae token', async () => {
    await cambiar('/recuperar-contrasena', 'Clave1234', 'Clave1234');
    expect(await screen.findByRole('alert')).toHaveTextContent('El enlace de recuperación no es válido');
    expect(api.llamadas('POST /auth/reset-password')).toHaveLength(0);
  });

  it('cambia la contraseña con el token del enlace', async () => {
    api.on('POST /auth/reset-password', () => ({ message: 'Contraseña actualizada' }));
    await cambiar('/recuperar-contrasena?token=abc', 'Clave1234', 'Clave1234');
    expect(await screen.findByRole('status')).toHaveTextContent('Contraseña actualizada');
    expect(api.ultima('POST /auth/reset-password').body).toEqual({ token: 'abc', newPassword: 'Clave1234' });
  });
});

describe('protección de rutas', () => {
  it('un estudiante no entra al panel de administración ni ve su enlace', async () => {
    abrir('/admin');
    await waitFor(() => expect(rutaActual()).toBe('/'));
    expect(screen.queryByRole('link', { name: 'Admin' })).not.toBeInTheDocument();
    expect(api.llamadas('GET /admin/stats')).toHaveLength(0);
  });

  it('un visitante que abre el panel va al inicio de sesión', async () => {
    abrir('/admin', { usuario: null });
    await waitFor(() => expect(rutaActual()).toBe('/login'));
  });

  it('quien ya inició sesión no vuelve a ver el formulario', async () => {
    abrir('/login');
    await waitFor(() => expect(rutaActual()).toBe('/'));
  });

  it('una dirección desconocida lleva al inicio', async () => {
    abrir('/no-existe', { usuario: null });
    await waitFor(() => expect(rutaActual()).toBe('/'));
  });

  it('una sesión guardada que el backend rechaza se cierra', async () => {
    iniciarSesion(estudiante);
    api.on('GET /usuarios/me', () => apiError(404, 'Usuario no encontrado'));
    abrir('/perfil', { usuario: null });
    await waitFor(() => expect(rutaActual()).toBe('/login'));
    expect(localStorage.getItem('accessToken')).toBeNull();
  });
});

describe('menú e inicio', () => {
  it('cerrar sesión borra los datos guardados', async () => {
    const user = abrir('/');
    await user.click(await screen.findByRole('button', { name: 'Cerrar sesión' }));
    expect(await screen.findByRole('link', { name: 'Crear cuenta' })).toBeInTheDocument();
    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.getItem('user')).toBeNull();
  });

  it('el menú móvil se abre, navega y se cierra', async () => {
    const user = abrir('/', { usuario: null });
    await user.click(await screen.findByRole('button', { name: 'Abrir menú' }));
    const menu = screen.getByRole('navigation', { name: 'Menú móvil' });
    await user.click(within(menu).getByRole('link', { name: 'Iniciar sesión' }));
    expect(rutaActual()).toBe('/login');
    expect(screen.queryByRole('navigation', { name: 'Menú móvil' })).not.toBeInTheDocument();
  });

  it('el administrador ve el estado del sistema y el enlace al panel', async () => {
    api.on('GET /status', () => ({ application: 'duoc-connect', version: '1.0.0', status: 'UP' }));
    abrir('/', { usuario: administrador });
    expect(await screen.findByText('Conectada')).toBeInTheDocument();
    expect(screen.getByText('1.0.0')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Admin' })).toBeInTheDocument();
  });
});
