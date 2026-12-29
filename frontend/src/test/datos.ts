import type { AdminUsuario } from '@/features/admin/types/admin.types';
import type { CompaneroRecomendacion, PerfilProyecto } from '@/features/companions/types/companion.types';
import type { Pregunta, Respuesta } from '@/features/forum/types/forum.types';
import type { Grupo, MensajeGrupo, MiembroGrupo } from '@/features/groups/types/group.types';
import type { InvitacionDirecta } from '@/features/invitations/types/invitation.types';
import type { Apunte } from '@/features/notes/types/note.types';
import type { Usuario } from '@/shared/types/api.types';

const FECHA = '2026-05-04T15:30:00Z';

export const CARRERAS = [
  { id: 'c1', nombre: 'Ingeniería en Informática', codigo: 'INF' },
  { id: 'c2', nombre: 'Automatización y Robótica', codigo: 'ROB' },
];
export const SEDES = [
  { id: 's1', nombre: 'Maipú', ciudad: 'Santiago' },
  { id: 's2', nombre: 'Viña del Mar', ciudad: 'Viña del Mar' },
];
export const HABILIDADES = [
  { id: 'h1', nombre: 'Java' },
  { id: 'h2', nombre: 'React' },
];
export const ASIGNATURAS: Record<string, Array<{ id: string; nombre: string; codigo: string }>> = {
  c1: [
    { id: 'a1', nombre: 'Bases de Datos', codigo: 'BDD' },
    { id: 'a2', nombre: 'Arquitectura de Software', codigo: 'ARQ' },
  ],
};

export const estudiante: Usuario = {
  id: 'u1',
  nombre: 'Ana Soto',
  email: 'ana.soto@duocuc.cl',
  carreraId: 'c1',
  carreraNombre: 'Ingeniería en Informática',
  sedeId: 's1',
  sedeNombre: 'Maipú',
  semestre: 4,
  fotoUrl: null,
  rol: 'ESTUDIANTE',
  createdAt: FECHA,
};

export const administrador: Usuario = { ...estudiante, id: 'admin', nombre: 'Marta Rojas', rol: 'ADMINISTRADOR' };

export function pagina<T>(content: T[], extra: { page?: number; totalPages?: number; last?: boolean } = {}) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1, last: true, ...extra };
}

export function grupo(extra: Partial<Grupo> = {}): Grupo {
  return {
    id: 'g1',
    nombre: 'Estudio BDD',
    descripcion: 'Repaso para la prueba',
    carreraId: 'c1',
    carreraNombre: 'Ingeniería en Informática',
    asignaturaId: 'a1',
    asignaturaNombre: 'Bases de Datos',
    creadorId: 'u1',
    creadorNombre: 'Ana Soto',
    maxMiembros: 20,
    miembrosActuales: 2,
    privado: false,
    codigoInvitacion: 'ABC123',
    esMiembro: true,
    rolEnGrupo: 'ADMIN_GRUPO',
    createdAt: FECHA,
    ...extra,
  };
}

export function miembro(extra: Partial<MiembroGrupo> = {}): MiembroGrupo {
  return {
    usuarioId: 'u1',
    nombre: 'Ana Soto',
    email: 'ana.soto@duocuc.cl',
    fotoUrl: null,
    rol: 'ADMIN_GRUPO',
    joinedAt: FECHA,
    ...extra,
  };
}

export function mensaje(extra: Partial<MensajeGrupo> = {}): MensajeGrupo {
  return {
    id: 'm1',
    grupoId: 'g1',
    usuarioId: 'u2',
    usuarioNombre: 'Benjamín Díaz',
    usuarioFotoUrl: null,
    contenido: 'Hola a todos',
    createdAt: FECHA,
    ...extra,
  };
}

export function apunte(extra: Partial<Apunte> = {}): Apunte {
  return {
    id: 'ap1',
    titulo: 'Normalización',
    descripcion: 'Resumen de la unidad 2',
    usuarioId: 'u2',
    usuarioNombre: 'Benjamín Díaz',
    carreraId: 'c1',
    carreraNombre: 'Ingeniería en Informática',
    asignaturaId: 'a1',
    asignaturaNombre: 'Bases de Datos',
    nombreArchivo: 'normalizacion.pdf',
    tamanoBytes: 2048,
    promedioValoracion: 4.5,
    totalValoraciones: 2,
    descargas: 7,
    miValoracion: null,
    createdAt: FECHA,
    ...extra,
  };
}

export function respuesta(extra: Partial<Respuesta> = {}): Respuesta {
  return {
    id: 'r1',
    preguntaId: 'p1',
    usuarioId: 'u2',
    usuarioNombre: 'Benjamín Díaz',
    contenido: 'Agrega un índice',
    votos: 1,
    votado: false,
    aceptada: false,
    createdAt: FECHA,
    ...extra,
  };
}

export function pregunta(extra: Partial<Pregunta> = {}): Pregunta {
  return {
    id: 'p1',
    titulo: '¿Cómo optimizo esta consulta?',
    contenido: 'Tarda diez segundos en responder',
    usuarioId: 'u1',
    usuarioNombre: 'Ana Soto',
    carreraId: 'c1',
    carreraNombre: 'Ingeniería en Informática',
    asignaturaId: 'a1',
    asignaturaNombre: 'Bases de Datos',
    tematicaGeneral: false,
    imagenUrl: null,
    votos: 3,
    votado: false,
    totalRespuestas: 1,
    resuelta: false,
    createdAt: FECHA,
    respuestas: [respuesta()],
    ...extra,
  };
}

export function perfil(extra: Partial<PerfilProyecto> = {}): PerfilProyecto {
  return {
    usuarioId: 'u1',
    nombre: 'Ana Soto',
    fotoUrl: null,
    carreraNombre: 'Ingeniería en Informática',
    sedeNombre: 'Maipú',
    semestre: 4,
    buscandoCompanero: true,
    bio: 'Me gusta el backend',
    visibilidad: 'SOLO_CARRERA',
    asignaturas: [{ id: 'a1', nombre: 'Bases de Datos' }],
    habilidades: [{ id: 'h1', nombre: 'Java', nivel: 'AVANZADO' }],
    disponibilidades: [{ diaSemana: 0, horaInicio: '08:00:00', horaFin: '12:00:00' }],
    ...extra,
  };
}

export function companero(extra: Partial<CompaneroRecomendacion> = {}): CompaneroRecomendacion {
  return {
    usuarioId: 'u2',
    nombre: 'Benjamín Díaz',
    fotoUrl: null,
    carreraNombre: 'Ingeniería en Informática',
    sedeNombre: 'Maipú',
    semestre: 5,
    bio: 'Busco equipo para el capstone',
    matchScore: 82,
    asignaturasEnComun: 2,
    habilidadesDestacadas: [{ nombre: 'React', nivel: 'INTERMEDIO' }],
    ...extra,
  };
}

export function invitacion(extra: Partial<InvitacionDirecta> = {}): InvitacionDirecta {
  return {
    id: 'i1',
    grupoId: 'g1',
    grupoNombre: 'Estudio BDD',
    grupoDescripcion: 'Repaso para la prueba',
    carreraNombre: 'Ingeniería en Informática',
    asignaturaNombre: 'Bases de Datos',
    miembros: 2,
    maxMiembros: 20,
    invitadorId: 'u2',
    invitadorNombre: 'Benjamín Díaz',
    invitadorFotoUrl: null,
    mensaje: '¿Te sumas?',
    estado: 'PENDIENTE',
    createdAt: FECHA,
    ...extra,
  };
}

export function adminUsuario(extra: Partial<AdminUsuario> = {}): AdminUsuario {
  const usuario = {
    id: 'u2',
    nombre: 'Benjamín Díaz',
    email: 'benjamin@duocuc.cl',
    carreraId: 'c1',
    carreraNombre: 'Ingeniería en Informática',
    sedeNombre: 'Maipú',
    rol: 'ESTUDIANTE' as const,
    activo: true,
    createdAt: FECHA,
    ...extra,
  };
  return usuario;
}
