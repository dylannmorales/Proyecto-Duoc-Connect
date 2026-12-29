import { useState } from 'react';
import type { Grupo } from '@/features/groups/types/group.types';
import { Button, FormAlert, Input } from '@/shared/components/ui/FormControls';
import { getApiErrorMessage } from '@/shared/utils/errors';

interface JoinGroupModalProps {
  grupo: Grupo | null;
  open: boolean;
  onClose: () => void;
  onJoin: (grupoId: string, codigo?: string) => Promise<void>;
}

export function JoinGroupModal({ grupo, open, onClose, onJoin }: JoinGroupModalProps) {
  const [codigo, setCodigo] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  if (!open || !grupo) return null;

  const currentGrupo = grupo;

  function cerrar() {
    setCodigo('');
    setError('');
    onClose();
  }

  async function handleJoin() {
    setError('');
    setLoading(true);
    try {
      await onJoin(currentGrupo.id, currentGrupo.privado ? codigo : undefined);
      cerrar();
    } catch (err) {
      setError(getApiErrorMessage(err, 'No se pudo unir al grupo'));
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="modal-overlay">
      <div className="modal-panel max-w-md">
        <h2 className="mb-2 text-xl font-bold">Unirse a {currentGrupo.nombre}</h2>
        <p className="mb-6 text-sm text-gray-600">
          {currentGrupo.privado
            ? 'Este grupo es privado. Ingresa el código de invitación.'
            : '¿Confirmas que quieres unirte a este grupo público?'}
        </p>

        {currentGrupo.privado && (
          <Input
            label="Código de invitación"
            name="codigo"
            value={codigo}
            onChange={(e) => setCodigo(e.target.value.toUpperCase())}
            placeholder="Ej: ABC123"
            className="mb-4"
            required
          />
        )}

        {error && (
          <div className="mb-4">
            <FormAlert message={error} />
          </div>
        )}

        <div className="flex justify-end gap-3">
          <Button type="button" variant="secondary" onClick={cerrar}>
            Cancelar
          </Button>
          <Button type="button" onClick={handleJoin} loading={loading}>
            Unirse
          </Button>
        </div>
      </div>
    </div>
  );
}
