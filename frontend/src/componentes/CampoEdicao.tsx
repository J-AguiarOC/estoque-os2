import { useRef, useState, type KeyboardEvent } from 'react';

interface Props<T> {
  id?: string;
  /** rótulo para leitor de tela */
  rotulo: string;
  /** texto do valor atual, no formato de edição ("1,5", "12,50") */
  texto: string;
  /** converte o digitado; null = inválido */
  ler: (texto: string) => T | null;
  aoConfirmar: (valor: T) => void;
  /** depois de Enter ou Esc (a tela de venda devolve o foco ao campo de código) */
  aoTerminar?: () => void;
  className?: string;
}

/**
 * Campo que edita um valor e só o aplica no Enter ou ao sair. Esc desfaz e não chega à tela
 * (que usaria o Esc para cancelar o item). Inválido no Enter: fica vermelho; ao sair: volta ao anterior.
 */
export function CampoEdicao<T>({ id, rotulo, texto, ler, aoConfirmar, aoTerminar, className }: Props<T>) {
  const [editando, setEditando] = useState<string | null>(null);
  const [invalido, setInvalido] = useState(false);
  const ignorarSaida = useRef(false);

  function confirmar(valor: string): boolean {
    const v = ler(valor);
    if (v === null) {
      setInvalido(true);
      return false;
    }
    aoConfirmar(v);
    setEditando(null);
    setInvalido(false);
    return true;
  }

  function aoTeclar(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'Enter') {
      e.preventDefault();
      e.stopPropagation();
      if (editando === null || confirmar(editando)) {
        ignorarSaida.current = true;
        aoTerminar?.();
      }
    } else if (e.key === 'Escape') {
      e.preventDefault();
      e.stopPropagation();
      setEditando(null);
      setInvalido(false);
      ignorarSaida.current = true;
      aoTerminar?.();
    }
  }

  return (
    <input
      id={id}
      aria-label={rotulo}
      aria-invalid={invalido}
      className={`campo-edicao ${invalido ? 'invalido' : ''} ${className ?? ''}`}
      value={editando ?? texto}
      inputMode="decimal"
      autoComplete="off"
      spellCheck={false}
      onFocus={(e) => {
        ignorarSaida.current = false;
        setEditando(texto);
        e.currentTarget.select();
      }}
      onChange={(e) => {
        setEditando(e.target.value);
        setInvalido(false);
      }}
      onBlur={() => {
        if (ignorarSaida.current) {
          ignorarSaida.current = false;
        } else if (editando !== null && !confirmar(editando)) {
          setInvalido(false);
        }
        setEditando(null);
      }}
      onKeyDown={aoTeclar}
    />
  );
}
