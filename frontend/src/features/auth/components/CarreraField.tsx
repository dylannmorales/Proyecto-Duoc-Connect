import { useQuery } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { getCarreras } from '@/features/auth/services/authService';
import { Input, Select } from '@/shared/components/ui/FormControls';

interface CarreraFieldProps {
  value: string;
  onChange: (carreraId: string) => void;
  error?: string;
}

/**
 * Carrera de un grupo, apunte o pregunta. El estudiante publica siempre en la suya, así que la ve
 * fija; solo el administrador puede elegir otra.
 */
export function CarreraField({ value, onChange, error }: CarreraFieldProps) {
  const { user } = useAuth();
  const carrerasQuery = useQuery({ queryKey: ['carreras'], queryFn: getCarreras });
  const carreras = carrerasQuery.data ?? [];

  if (user?.rol !== 'ADMINISTRADOR') {
    const nombre = carreras.find((c) => c.id === value)?.nombre ?? user?.carreraNombre ?? '';
    return <Input label="Carrera" name="carrera" value={nombre} disabled hint="Solo se comparte con tu carrera." />;
  }

  return (
    <Select
      label="Carrera"
      // Id propio: la página de atrás tiene un filtro que ya usa "carreraId".
      id="form-carrera"
      name="carreraId"
      value={value}
      onChange={(e) => onChange(e.target.value)}
      options={carreras.map((c) => ({ value: c.id, label: c.nombre }))}
      error={error}
      required
    />
  );
}
