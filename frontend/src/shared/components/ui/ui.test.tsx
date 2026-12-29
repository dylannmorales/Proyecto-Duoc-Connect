import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { Avatar, initials } from './Avatar';
import { Combobox } from './Combobox';
import { CopyLinkButton } from './CopyLinkButton';
import { EmailChipsInput, InvitationResults } from './EmailChipsInput';
import { ChoiceChips, FileDropzone, FormModal } from './FormKit';

const SEDES = ['Alameda', 'Antonio Varas', 'Maipú', 'Melipilla', 'Plaza Oeste', 'Puente Alto', 'San Joaquín', 'Viña del Mar'];

function Selector({ nombres = SEDES, onChange = () => {} }: { nombres?: string[]; onChange?: (v: string) => void }) {
  const [valor, setValor] = useState('');
  return (
    <Combobox
      value={valor}
      options={nombres.map((n) => ({ value: n, label: n }))}
      onChange={(e) => {
        setValor(e.target.value);
        onChange(e.target.value);
      }}
    />
  );
}

describe('Combobox', () => {
  it('busca sin importar tildes ni mayúsculas', async () => {
    const user = userEvent.setup();
    render(<Selector />);
    await user.click(screen.getByRole('combobox'));
    await user.keyboard('VINA');
    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual([expect.stringContaining('Viña del Mar')]);
    await user.keyboard('{Enter}');
    expect(screen.getByRole('combobox')).toHaveTextContent('Viña del Mar');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
  });

  it('avisa cuando la búsqueda no encuentra nada', async () => {
    const user = userEvent.setup();
    render(<Selector />);
    await user.click(screen.getByRole('combobox'));
    await user.keyboard('zzz');
    expect(screen.getByText('Sin resultados')).toBeInTheDocument();
  });

  it('se maneja solo con el teclado', async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    render(<Selector nombres={['Maipú', 'Alameda']} onChange={onChange} />);
    screen.getByRole('combobox').focus();
    await user.keyboard('{ArrowDown}{ArrowDown}{ArrowDown}{ArrowUp}{Enter}');
    expect(onChange).toHaveBeenCalledWith('Maipú');
  });

  it('se cierra con Escape o con un clic afuera sin cambiar el valor', async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    render(<Selector onChange={onChange} />);
    await user.click(screen.getByRole('combobox'));
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    await user.click(screen.getByRole('combobox'));
    fireEvent.mouseDown(document.body);
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    expect(onChange).not.toHaveBeenCalled();
  });
});

function Correos() {
  const [correos, setCorreos] = useState<string[]>([]);
  return (
    <>
      <EmailChipsInput id="correos" value={correos} onChange={setCorreos} />
      <output>{correos.join('|')}</output>
    </>
  );
}

describe('EmailChipsInput', () => {
  it('separa por coma, espacio y Enter, y no repite correos', async () => {
    const user = userEvent.setup();
    render(<Correos />);
    await user.type(screen.getByLabelText('Agregar personas'), 'Ana@duocuc.cl,benja@duocuc.cl ana@duocuc.cl{Enter}');
    expect(screen.getByRole('status')).toHaveTextContent('ana@duocuc.cl|benja@duocuc.cl');
  });

  it('acepta una lista pegada y agrega el último al salir del campo', async () => {
    const user = userEvent.setup();
    render(<Correos />);
    await user.click(screen.getByLabelText('Agregar personas'));
    await user.paste('a@duocuc.cl; b@duocuc.cl, c@duocuc.cl');
    await user.tab();
    expect(screen.getByRole('status')).toHaveTextContent('a@duocuc.cl|b@duocuc.cl|c@duocuc.cl');
  });

  it('advierte sobre correos externos y permite quitarlos', async () => {
    const user = userEvent.setup();
    render(<Correos />);
    await user.type(screen.getByLabelText('Agregar personas'), 'ana@gmail.com,b@duocuc.cl,');
    expect(screen.getByText(/Solo se puede invitar a correos institucionales/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Quitar ana@gmail.com' }));
    expect(screen.queryByText(/Solo se puede invitar/)).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('Agregar personas'), '{Backspace}');
    expect(screen.getByRole('status')).toBeEmptyDOMElement();
  });

  it('InvitationResults muestra el resultado de cada correo', () => {
    render(<InvitationResults resultados={[{ email: 'x@duocuc.cl', estado: 'ENVIADA', mensaje: 'Invitación enviada' }]} />);
    expect(screen.getByRole('listitem')).toHaveTextContent('x@duocuc.clInvitación enviada');
  });
});

describe('FileDropzone', () => {
  function Zona({ onChange = vi.fn() }: { onChange?: (f: File | null) => void }) {
    const [file, setFile] = useState<File | null>(null);
    return (
      <FileDropzone
        label="PDF"
        file={file}
        accept={['application/pdf', '.pdf']}
        acceptLabel="PDF"
        maxBytes={1024}
        onChange={(f) => {
          setFile(f);
          onChange(f);
        }}
      />
    );
  }
  const soltar = (file: File) =>
    fireEvent.drop(screen.getByRole('button', { name: /Arrastra tu archivo/ }), { dataTransfer: { files: [file] } });

  it('rechaza archivos de otro tipo o demasiado grandes', () => {
    const onChange = vi.fn();
    render(<Zona onChange={onChange} />);
    soltar(new File(['x'], 'virus.exe', { type: 'application/x-msdownload' }));
    expect(screen.getByText('Solo se aceptan archivos PDF.')).toBeInTheDocument();
    soltar(new File(['x'.repeat(2048)], 'grande.pdf', { type: 'application/pdf' }));
    expect(screen.getByText('El archivo pesa 2 KB. El máximo es 1 KB.')).toBeInTheDocument();
    expect(onChange).not.toHaveBeenCalled();
  });

  it('acepta un PDF válido y permite quitarlo', async () => {
    const user = userEvent.setup();
    render(<Zona />);
    soltar(new File(['hola'], 'apunte.pdf', { type: 'application/pdf' }));
    expect(screen.getByText('apunte.pdf')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Quitar' }));
    expect(screen.queryByText('apunte.pdf')).not.toBeInTheDocument();
  });
});

describe('FormModal', () => {
  const modal = (props: { onClose: () => void; submitting?: boolean }) => (
    <FormModal open title="Crear" submitLabel="Guardar" onSubmit={vi.fn()} {...props}>
      <p>Contenido</p>
    </FormModal>
  );

  it('Escape cierra la ventana, salvo mientras se está enviando', async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const { rerender, unmount } = render(modal({ onClose, submitting: true }));
    await user.keyboard('{Escape}');
    expect(onClose).not.toHaveBeenCalled();
    rerender(modal({ onClose }));
    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledOnce();
    expect(document.body.style.overflow).toBe('hidden');
    unmount();
    expect(document.body.style.overflow).toBe('');
  });
});

it('ChoiceChips no deja elegir una opción deshabilitada', async () => {
  const user = userEvent.setup();
  const onChange = vi.fn();
  render(
    <ChoiceChips label="Máximo" value={20} onChange={onChange} options={[{ value: 5, label: '5', disabled: true }, { value: 20, label: '20' }, { value: 30, label: '30' }]} />,
  );
  await user.click(screen.getByRole('radio', { name: '5' }));
  await user.click(screen.getByRole('radio', { name: '30' }));
  expect(onChange.mock.calls).toEqual([[30]]);
  expect(screen.getByRole('radio', { name: '20' })).toBeChecked();
});

it('CopyLinkButton copia el vínculo y lo confirma', async () => {
  const user = userEvent.setup();
  render(<CopyLinkButton link="https://ejemplo.cl/grupos/unirse/ABC123" />);
  await user.click(screen.getByRole('button', { name: /Copiar vínculo/ }));
  expect(await screen.findByText('Copiado')).toBeInTheDocument();
  expect(await navigator.clipboard.readText()).toBe('https://ejemplo.cl/grupos/unirse/ABC123');
});

it('Avatar usa la foto o las iniciales de nombre y apellido', () => {
  expect(initials('ana maría soto')).toBe('AS');
  expect(initials('Ana')).toBe('A');
  render(<Avatar nombre="Ana Soto" fotoUrl="/uploads/ana.png" />);
  expect(screen.getByRole('img', { name: 'Ana Soto' })).toHaveAttribute('src', '/uploads/ana.png');
});
