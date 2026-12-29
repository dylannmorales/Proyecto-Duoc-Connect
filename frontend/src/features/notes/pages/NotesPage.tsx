import { useState } from 'react';
import { PageHeader } from '@/shared/components/ui/PageHeader';
import { IconBook } from '@/shared/components/ui/Icons';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { getCarreras } from '@/features/auth/services/authService';
import { getAsignaturas } from '@/features/groups/services/groupsService';
import { NoteCard } from '@/features/notes/components/NoteCard';
import { ShareNoteModal } from '@/features/notes/components/ShareNoteModal';
import { UploadNoteModal } from '@/features/notes/components/UploadNoteModal';
import {
  descargarApunte,
  searchApuntes,
  uploadApunte,
  valorarApunte,
} from '@/features/notes/services/notesService';
import type { Apunte, UploadApuntePayload } from '@/features/notes/types/note.types';
import { Button, FormAlert, Input, Select } from '@/shared/components/ui/FormControls';
import { useDebounce } from '@/shared/hooks/useDebounce';
import { getApiErrorMessage } from '@/shared/utils/errors';

export function NotesPage() {
  const queryClient = useQueryClient();
  const { user } = useAuth();

  const [search, setSearch] = useState('');
  const [carreraId, setCarreraId] = useState('');
  const [asignaturaId, setAsignaturaId] = useState('');
  const [page, setPage] = useState(0);
  const [showUpload, setShowUpload] = useState(false);
  const [error, setError] = useState('');
  const [shareApunte, setShareApunte] = useState<Apunte | null>(null);

  // El estudiante solo ve contenido de su carrera (lo aplica el backend); el administrador puede filtrar.
  const esAdmin = user?.rol === 'ADMINISTRADOR';
  const carreraAsignaturas = esAdmin ? carreraId : (user?.carreraId ?? '');
  const debouncedSearch = useDebounce(search, 300);

  const carrerasQuery = useQuery({ queryKey: ['carreras'], queryFn: getCarreras, enabled: esAdmin });
  const asignaturasQuery = useQuery({
    queryKey: ['asignaturas', carreraAsignaturas],
    queryFn: () => getAsignaturas(carreraAsignaturas),
    enabled: !!carreraAsignaturas,
  });

  const apuntesQuery = useQuery({
    queryKey: ['apuntes', debouncedSearch, carreraId, asignaturaId, page],
    queryFn: () =>
      searchApuntes({
        q: debouncedSearch || undefined,
        carreraId: carreraId || undefined,
        asignaturaId: asignaturaId || undefined,
        page,
      }),
  });

  async function handleUpload(payload: UploadApuntePayload) {
    setError('');
    await uploadApunte(payload);
    setPage(0);
    await queryClient.invalidateQueries({ queryKey: ['apuntes'] });
  }

  async function handleDownload(apunte: Apunte) {
    setError('');
    try {
      await descargarApunte(apunte);
      await queryClient.invalidateQueries({ queryKey: ['apuntes'] });
    } catch (err) {
      setError(getApiErrorMessage(err, 'No se pudo descargar el apunte'));
    }
  }

  async function handleRate(apunte: Apunte, puntuacion: number) {
    setError('');
    try {
      await valorarApunte(apunte.id, puntuacion);
      await queryClient.invalidateQueries({ queryKey: ['apuntes'] });
    } catch (err) {
      setError(getApiErrorMessage(err, 'No se pudo guardar la valoración'));
    }
  }

  const apuntes = apuntesQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        title="Banco de apuntes"
        description={
          esAdmin
            ? 'Comparte, descarga y valora material académico en PDF.'
            : `Comparte, descarga y valora material en PDF de ${user?.carreraNombre ?? 'tu carrera'}.`
        }
        icon={<IconBook className="h-6 w-6" />}
        actions={
          <>
            <Button onClick={() => setShowUpload(true)}>Subir apunte</Button>
          </>
        }
      />

      {error && <FormAlert message={error} />}

      {apuntesQuery.isError && (
        <FormAlert message={getApiErrorMessage(apuntesQuery.error, 'No se pudieron cargar los apuntes')} />
      )}

      <div className={`filter-bar grid gap-4 ${esAdmin ? 'md:grid-cols-3' : 'md:grid-cols-2'}`}>
        <Input
          label="Buscar"
          name="q"
          value={search}
          onChange={(e) => {
            setSearch(e.target.value);
            setPage(0);
          }}
          placeholder="Título o descripción..."
        />
        {esAdmin && (
          <Select
            label="Carrera"
            name="carreraId"
            value={carreraId}
            onChange={(e) => {
              setCarreraId(e.target.value);
              setAsignaturaId('');
              setPage(0);
            }}
            options={(carrerasQuery.data ?? []).map((c) => ({ value: c.id, label: c.nombre }))}
            placeholder="Todas las carreras"
          />
        )}
        <Select
          label="Asignatura"
          name="asignaturaId"
          value={asignaturaId}
          onChange={(e) => {
            setAsignaturaId(e.target.value);
            setPage(0);
          }}
          options={(asignaturasQuery.data ?? []).map((a) => ({ value: a.id, label: a.nombre }))}
          placeholder="Todas las asignaturas"
          disabled={!carreraAsignaturas}
        />
      </div>

      {apuntesQuery.isLoading && <p className="text-gray-500">Cargando apuntes...</p>}

      {!apuntesQuery.isLoading && !apuntesQuery.isError && apuntes.length === 0 && (
        <div className="empty-state">
          <p className="text-gray-600">No se encontraron apuntes con esos filtros.</p>
          <Button className="mt-4" onClick={() => setShowUpload(true)}>
            Subir el primero
          </Button>
        </div>
      )}

      <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
        {apuntes.map((apunte) => (
          <NoteCard
            key={apunte.id}
            apunte={apunte}
            esPropio={apunte.usuarioId === user?.id}
            onDownload={handleDownload}
            onRate={handleRate}
            onShare={setShareApunte}
          />
        ))}
      </div>

      {apuntesQuery.data && apuntesQuery.data.totalPages > 1 && (
        <div className="flex items-center justify-center gap-3">
          <Button variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            Anterior
          </Button>
          <span className="text-sm text-gray-600">
            Página {page + 1} de {apuntesQuery.data.totalPages}
          </span>
          <Button
            variant="secondary"
            disabled={apuntesQuery.data.last}
            onClick={() => setPage((p) => p + 1)}
          >
            Siguiente
          </Button>
        </div>
      )}

      <ShareNoteModal apunte={shareApunte} onClose={() => setShareApunte(null)} />

      <UploadNoteModal
        open={showUpload}
        onClose={() => setShowUpload(false)}
        onSubmit={handleUpload}
      />
    </div>
  );
}
